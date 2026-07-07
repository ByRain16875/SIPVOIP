package org.pc.storage;

import org.pc.group.GroupMember;
import org.pc.group.GroupRole;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class GroupMemberDao {
    private final Connection connection;

    public GroupMemberDao(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public void upsert(GroupMember member) {
        Objects.requireNonNull(member, "member");
        if (!update(member)) {
            insert(member);
        }
    }

    public void replaceMembers(String groupId, List<GroupMember> members) {
        deleteByGroupId(groupId);
        for (GroupMember member : members) {
            if (member != null && member.userId() > 0) {
                upsert(member);
            }
        }
    }

    public List<GroupMember> findByGroupId(String groupId) {
        String sql = "SELECT * FROM group_members WHERE group_id = ? ORDER BY role ASC, joined_at ASC";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<GroupMember> members = new ArrayList<>();
                while (resultSet.next()) {
                    members.add(mapMember(resultSet));
                }
                return members;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find group members", e);
        }
    }

    public void delete(String groupId, long userId) {
        String sql = "DELETE FROM group_members WHERE group_id = ? AND user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            statement.setLong(2, userId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete group member", e);
        }
    }

    public void deleteByGroupId(String groupId) {
        String sql = "DELETE FROM group_members WHERE group_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete group members", e);
        }
    }

    private void insert(GroupMember member) {
        String sql = "INSERT INTO group_members("
                + "group_id, user_id, username, display_name, group_nickname, role, joined_at"
                + ") VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindMember(statement, member);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to insert group member", e);
        }
    }

    private boolean update(GroupMember member) {
        String sql = "UPDATE group_members SET "
                + "username = ?, display_name = ?, group_nickname = ?, role = ?, joined_at = ? "
                + "WHERE group_id = ? AND user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, member.username());
            statement.setString(2, member.displayName());
            statement.setString(3, member.groupNickname());
            statement.setString(4, member.role().name());
            statement.setLong(5, member.joinedAt());
            statement.setString(6, member.groupId());
            statement.setLong(7, member.userId());
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update group member", e);
        }
    }

    private void bindMember(PreparedStatement statement, GroupMember member) throws SQLException {
        statement.setString(1, member.groupId());
        statement.setLong(2, member.userId());
        statement.setString(3, member.username());
        statement.setString(4, member.displayName());
        statement.setString(5, member.groupNickname());
        statement.setString(6, member.role().name());
        statement.setLong(7, member.joinedAt());
    }

    private GroupMember mapMember(ResultSet resultSet) throws SQLException {
        return new GroupMember(
                resultSet.getString("group_id"),
                resultSet.getLong("user_id"),
                resultSet.getString("username"),
                resultSet.getString("display_name"),
                resultSet.getString("group_nickname"),
                enumValue(GroupRole.class, resultSet.getString("role"), GroupRole.MEMBER),
                resultSet.getLong("joined_at")
        );
    }

    private static <E extends Enum<E>> E enumValue(Class<E> enumType, String value, E defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Enum.valueOf(enumType, value);
        } catch (IllegalArgumentException exception) {
            return defaultValue;
        }
    }
}
