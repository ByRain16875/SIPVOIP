package org.pc.storage;

import org.pc.contact.ContactRequest;
import org.pc.contact.ContactRequestStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ContactRequestDao {
    private final Connection connection;

    public ContactRequestDao(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public void upsert(ContactRequest request) {
        Objects.requireNonNull(request, "request");
        if (!update(request)) {
            insert(request);
        }
    }

    public Optional<ContactRequest> findById(String requestId) {
        String sql = "SELECT * FROM contact_requests WHERE request_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, requestId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapRequest(resultSet)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find contact request", e);
        }
    }

    public List<ContactRequest> findPending() {
        String sql = "SELECT * FROM contact_requests WHERE status = ? ORDER BY created_at DESC";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, ContactRequestStatus.PENDING.name());
            try (ResultSet resultSet = statement.executeQuery()) {
                List<ContactRequest> requests = new ArrayList<>();
                while (resultSet.next()) {
                    requests.add(mapRequest(resultSet));
                }
                return requests;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find pending contact requests", e);
        }
    }

    private void insert(ContactRequest request) {
        String sql = "INSERT INTO contact_requests("
                + "request_id, from_user_id, from_username, to_user_id, remark, status, created_at, handled_at"
                + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindRequest(statement, request);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to insert contact request", e);
        }
    }

    private boolean update(ContactRequest request) {
        String sql = "UPDATE contact_requests SET "
                + "from_user_id = ?, from_username = ?, to_user_id = ?, remark = ?, status = ?, created_at = ?, handled_at = ? "
                + "WHERE request_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, request.fromUserId());
            statement.setString(2, request.fromUsername());
            statement.setLong(3, request.toUserId());
            statement.setString(4, request.remark());
            statement.setString(5, request.status().name());
            statement.setLong(6, request.createdAt());
            statement.setLong(7, request.handledAt());
            statement.setString(8, request.requestId());
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update contact request", e);
        }
    }

    private void bindRequest(PreparedStatement statement, ContactRequest request) throws SQLException {
        statement.setString(1, request.requestId());
        statement.setLong(2, request.fromUserId());
        statement.setString(3, request.fromUsername());
        statement.setLong(4, request.toUserId());
        statement.setString(5, request.remark());
        statement.setString(6, request.status().name());
        statement.setLong(7, request.createdAt());
        statement.setLong(8, request.handledAt());
    }

    private ContactRequest mapRequest(ResultSet resultSet) throws SQLException {
        return new ContactRequest(
                resultSet.getString("request_id"),
                resultSet.getLong("from_user_id"),
                resultSet.getString("from_username"),
                resultSet.getLong("to_user_id"),
                resultSet.getString("remark"),
                enumValue(ContactRequestStatus.class, resultSet.getString("status"), ContactRequestStatus.PENDING),
                resultSet.getLong("created_at"),
                resultSet.getLong("handled_at")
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
