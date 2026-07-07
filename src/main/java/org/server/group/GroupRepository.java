package org.server.group;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.pc.group.Group;
import org.pc.group.GroupMember;
import org.pc.group.GroupRole;

public class GroupRepository {
    private final String jdbcUrl;
    private final String dbUser;
    private final String dbPassword;

    public GroupRepository() {
        this(
                property("sipvoip.db.url", "SIPVOIP_DB_URL", "jdbc:mysql://localhost:3306/sipvoip?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&createDatabaseIfNotExist=true"),
                property("sipvoip.db.user", "SIPVOIP_DB_USER", "sipvoip"),
                property("sipvoip.db.password", "SIPVOIP_DB_PASSWORD", "123456")
        );
    }

    public GroupRepository(String jdbcUrl, String dbUser, String dbPassword) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        this.dbUser = Objects.requireNonNull(dbUser, "dbUser");
        this.dbPassword = Objects.requireNonNull(dbPassword, "dbPassword");
    }

    public void initSchema() throws SQLException {
        String groupsSql = """
                CREATE TABLE IF NOT EXISTS `groups` (
                    group_id VARCHAR(128) PRIMARY KEY,
                    name VARCHAR(255),
                    avatar_url VARCHAR(2048),
                    owner_id BIGINT NOT NULL DEFAULT 0,
                    member_count INTEGER NOT NULL DEFAULT 0,
                    created_at BIGINT NOT NULL DEFAULT 0,
                    updated_at BIGINT NOT NULL DEFAULT 0,
                    updated_timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    KEY idx_groups_updated_at (updated_at),
                    KEY idx_groups_owner (owner_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;
        String membersSql = """
                CREATE TABLE IF NOT EXISTS group_members (
                    group_id VARCHAR(128) NOT NULL,
                    user_id BIGINT NOT NULL DEFAULT 0,
                    username VARCHAR(255),
                    display_name VARCHAR(255),
                    group_nickname VARCHAR(255),
                    role VARCHAR(32) NOT NULL,
                    joined_at BIGINT NOT NULL DEFAULT 0,
                    updated_timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    PRIMARY KEY (group_id, user_id),
                    KEY idx_group_members_user_id (user_id),
                    CONSTRAINT fk_group_members_group FOREIGN KEY (group_id) REFERENCES `groups`(group_id) ON DELETE CASCADE
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;

        try (Connection connection = openConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(groupsSql);
            statement.execute(membersSql);
        }
    }

    public Group save(Group group) {
        Objects.requireNonNull(group, "group");
        requireText(group.groupId(), "groupId");
        Group normalized = normalizeGroup(group, Math.max(group.memberCount(), 0));
        try (Connection connection = openConnection()) {
            upsertGroup(connection, normalized);
            return normalized;
        } catch (SQLException exception) {
            throw new IllegalStateException("保存群组失败: " + exception.getMessage(), exception);
        }
    }

    public Group save(Group group, Collection<GroupMember> members) {
        Objects.requireNonNull(group, "group");
        requireText(group.groupId(), "groupId");
        List<GroupMember> normalizedMembers = normalizeMembers(group.groupId(), members);
        Group normalized = normalizeGroup(group, normalizedMembers.size());

        try (Connection connection = openConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                upsertGroup(connection, normalized);
                replaceMembers(connection, normalized.groupId(), normalizedMembers);
                connection.commit();
                return normalized;
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("保存群组成员失败: " + exception.getMessage(), exception);
        }
    }

    public Optional<Group> findById(String groupId) {
        requireText(groupId, "groupId");
        String sql = "SELECT * FROM `groups` WHERE group_id = ?";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapGroup(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("查询群组失败: " + exception.getMessage(), exception);
        }
    }

    public Optional<Group> rename(String groupId, String name) {
        requireText(groupId, "groupId");
        String sql = "UPDATE `groups` SET name = ?, updated_at = ? WHERE group_id = ?";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, normalize(name));
            statement.setLong(2, System.currentTimeMillis());
            statement.setString(3, groupId);
            if (statement.executeUpdate() == 0) {
                return Optional.empty();
            }
            return findById(groupId);
        } catch (SQLException exception) {
            throw new IllegalStateException("重命名群组失败: " + exception.getMessage(), exception);
        }
    }

    public void delete(String groupId) {
        requireText(groupId, "groupId");
        String sql = "DELETE FROM `groups` WHERE group_id = ?";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("删除群组失败: " + exception.getMessage(), exception);
        }
    }

    public void saveMember(GroupMember member) {
        Objects.requireNonNull(member, "member");
        requireText(member.groupId(), "groupId");
        saveMembers(member.groupId(), List.of(member));
    }

    public void saveMembers(String groupId, Collection<GroupMember> members) {
        requireText(groupId, "groupId");
        List<GroupMember> normalizedMembers = normalizeMembers(groupId, members);
        try (Connection connection = openConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                upsertMembers(connection, normalizedMembers);
                refreshMemberCount(connection, groupId);
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("保存群成员失败: " + exception.getMessage(), exception);
        }
    }

    public List<GroupMember> findMembers(String groupId) {
        requireText(groupId, "groupId");
        String sql = """
                SELECT * FROM group_members
                WHERE group_id = ?
                ORDER BY CASE role WHEN 'OWNER' THEN 0 WHEN 'ADMIN' THEN 1 ELSE 2 END, joined_at ASC, user_id ASC
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<GroupMember> members = new ArrayList<>();
                while (resultSet.next()) {
                    members.add(mapMember(resultSet));
                }
                return members;
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("查询群成员失败: " + exception.getMessage(), exception);
        }
    }

    public List<Long> findMemberIds(String groupId) {
        return findMembers(groupId).stream()
                .map(GroupMember::userId)
                .toList();
    }

    public void removeMember(String groupId, long userId) {
        requireText(groupId, "groupId");
        if (userId <= 0) {
            return;
        }

        String sql = "DELETE FROM group_members WHERE group_id = ? AND user_id = ?";
        try (Connection connection = openConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, groupId);
                statement.setLong(2, userId);
                statement.executeUpdate();
                refreshMemberCount(connection, groupId);
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("移除群成员失败: " + exception.getMessage(), exception);
        }
    }

    private void upsertGroup(Connection connection, Group group) throws SQLException {
        String sql = """
                INSERT INTO `groups` (group_id, name, avatar_url, owner_id, member_count, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    name = VALUES(name),
                    avatar_url = VALUES(avatar_url),
                    owner_id = VALUES(owner_id),
                    member_count = VALUES(member_count),
                    created_at = CASE WHEN created_at = 0 THEN VALUES(created_at) ELSE created_at END,
                    updated_at = VALUES(updated_at)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, group.groupId());
            statement.setString(2, group.name());
            statement.setString(3, group.avatarUrl());
            statement.setLong(4, group.ownerId());
            statement.setInt(5, group.memberCount());
            statement.setLong(6, group.createdAt());
            statement.setLong(7, group.updatedAt());
            statement.executeUpdate();
        }
    }

    private void replaceMembers(Connection connection, String groupId, List<GroupMember> members) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("DELETE FROM group_members WHERE group_id = ?")) {
            statement.setString(1, groupId);
            statement.executeUpdate();
        }
        upsertMembers(connection, members);
    }

    private void upsertMembers(Connection connection, List<GroupMember> members) throws SQLException {
        if (members.isEmpty()) {
            return;
        }

        String sql = """
                INSERT INTO group_members (group_id, user_id, username, display_name, group_nickname, role, joined_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    username = VALUES(username),
                    display_name = VALUES(display_name),
                    group_nickname = VALUES(group_nickname),
                    role = VALUES(role),
                    joined_at = CASE WHEN joined_at = 0 THEN VALUES(joined_at) ELSE joined_at END
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (GroupMember member : members) {
                statement.setString(1, member.groupId());
                statement.setLong(2, member.userId());
                statement.setString(3, member.username());
                statement.setString(4, member.displayName());
                statement.setString(5, member.groupNickname());
                statement.setString(6, member.role().name());
                statement.setLong(7, member.joinedAt());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private void refreshMemberCount(Connection connection, String groupId) throws SQLException {
        String sql = """
                UPDATE `groups`
                SET member_count = (SELECT COUNT(*) FROM group_members WHERE group_id = ?),
                    updated_at = ?
                WHERE group_id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            statement.setLong(2, System.currentTimeMillis());
            statement.setString(3, groupId);
            statement.executeUpdate();
        }
    }

    private Group mapGroup(ResultSet resultSet) throws SQLException {
        return new Group(
                resultSet.getString("group_id"),
                resultSet.getString("name"),
                resultSet.getString("avatar_url"),
                resultSet.getLong("owner_id"),
                resultSet.getInt("member_count"),
                resultSet.getLong("created_at"),
                resultSet.getLong("updated_at")
        );
    }

    private GroupMember mapMember(ResultSet resultSet) throws SQLException {
        return new GroupMember(
                resultSet.getString("group_id"),
                resultSet.getLong("user_id"),
                resultSet.getString("username"),
                resultSet.getString("display_name"),
                resultSet.getString("group_nickname"),
                parseRole(resultSet.getString("role")),
                resultSet.getLong("joined_at")
        );
    }

    private Group normalizeGroup(Group group, int memberCount) {
        long now = System.currentTimeMillis();
        long createdAt = group.createdAt() > 0 ? group.createdAt() : now;
        long updatedAt = group.updatedAt() > 0 ? group.updatedAt() : now;
        return new Group(
                group.groupId(),
                firstNonBlank(group.name(), group.groupId()),
                group.avatarUrl(),
                group.ownerId(),
                memberCount,
                createdAt,
                updatedAt
        );
    }

    private List<GroupMember> normalizeMembers(String groupId, Collection<GroupMember> members) {
        if (members == null || members.isEmpty()) {
            return List.of();
        }

        Map<Long, GroupMember> normalized = new LinkedHashMap<>();
        for (GroupMember member : members) {
            if (member == null || member.userId() <= 0) {
                continue;
            }
            String normalizedGroupId = firstNonBlank(member.groupId(), groupId);
            if (!groupId.equals(normalizedGroupId)) {
                continue;
            }
            normalized.put(member.userId(), new GroupMember(
                    groupId,
                    member.userId(),
                    member.username(),
                    member.displayName(),
                    member.groupNickname(),
                    member.role(),
                    member.joinedAt() > 0 ? member.joinedAt() : System.currentTimeMillis()
            ));
        }
        return new ArrayList<>(normalized.values());
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, dbUser, dbPassword);
    }

    private static GroupRole parseRole(String value) {
        if (value == null || value.isBlank()) {
            return GroupRole.MEMBER;
        }
        try {
            return GroupRole.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            return GroupRole.MEMBER;
        }
    }

    private static String firstNonBlank(String first, String second) {
        return isBlank(first) ? normalize(second) : first;
    }

    private static void requireText(String value, String name) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String property(String propertyName, String envName, String defaultValue) {
        String value = System.getProperty(propertyName);
        if (value == null || value.isBlank()) {
            value = System.getenv(envName);
        }
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
