package org.pc.storage;

import org.pc.group.Group;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class GroupDao {
    private final Connection connection;

    public GroupDao(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public void upsert(Group group) {
        Objects.requireNonNull(group, "group");
        if (!update(group)) {
            insert(group);
        }
    }

    public Optional<Group> findById(String groupId) {
        String sql = "SELECT * FROM groups WHERE group_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapGroup(resultSet)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find group", e);
        }
    }

    public List<Group> findAll() {
        String sql = "SELECT * FROM groups ORDER BY updated_at DESC, name ASC";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            List<Group> groups = new ArrayList<>();
            while (resultSet.next()) {
                groups.add(mapGroup(resultSet));
            }
            return groups;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find groups", e);
        }
    }

    public void delete(String groupId) {
        String sql = "DELETE FROM groups WHERE group_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, groupId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete group", e);
        }
    }

    private void insert(Group group) {
        String sql = "INSERT INTO groups("
                + "group_id, name, avatar_url, owner_id, member_count, created_at, updated_at"
                + ") VALUES (?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindGroup(statement, group);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to insert group", e);
        }
    }

    private boolean update(Group group) {
        String sql = "UPDATE groups SET "
                + "name = ?, avatar_url = ?, owner_id = ?, member_count = ?, created_at = ?, updated_at = ? "
                + "WHERE group_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, group.name());
            statement.setString(2, group.avatarUrl());
            statement.setLong(3, group.ownerId());
            statement.setInt(4, group.memberCount());
            statement.setLong(5, group.createdAt());
            statement.setLong(6, group.updatedAt());
            statement.setString(7, group.groupId());
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update group", e);
        }
    }

    private void bindGroup(PreparedStatement statement, Group group) throws SQLException {
        statement.setString(1, group.groupId());
        statement.setString(2, group.name());
        statement.setString(3, group.avatarUrl());
        statement.setLong(4, group.ownerId());
        statement.setInt(5, group.memberCount());
        statement.setLong(6, group.createdAt());
        statement.setLong(7, group.updatedAt());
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
}
