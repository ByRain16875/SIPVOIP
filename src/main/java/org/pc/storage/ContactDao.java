package org.pc.storage;

import org.pc.contact.Contact;
import org.pc.contact.ContactStatus;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ContactDao {
    private final Connection connection;

    public ContactDao(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public void upsert(Contact contact) {
        Objects.requireNonNull(contact, "contact");
        if (!update(contact)) {
            insert(contact);
        }
    }

    public List<Contact> findAll() {
        String sql = "SELECT * FROM contacts ORDER BY updated_at DESC, username ASC";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            List<Contact> contacts = new ArrayList<>();
            while (resultSet.next()) {
                contacts.add(mapContact(resultSet));
            }
            return contacts;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find contacts", e);
        }
    }

    public Optional<Contact> findByUserId(long userId) {
        String sql = "SELECT * FROM contacts WHERE user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapContact(resultSet)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find contact", e);
        }
    }

    public List<Contact> search(String keyword) {
        String sql = "SELECT * FROM contacts WHERE "
                + "LOWER(username) LIKE ? OR LOWER(display_name) LIKE ? OR LOWER(remark) LIKE ? "
                + "ORDER BY updated_at DESC, username ASC";
        String pattern = "%" + normalize(keyword).toLowerCase() + "%";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, pattern);
            statement.setString(2, pattern);
            statement.setString(3, pattern);
            try (ResultSet resultSet = statement.executeQuery()) {
                List<Contact> contacts = new ArrayList<>();
                while (resultSet.next()) {
                    contacts.add(mapContact(resultSet));
                }
                return contacts;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to search contacts", e);
        }
    }

    public void delete(long userId) {
        String sql = "DELETE FROM contacts WHERE user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete contact", e);
        }
    }

    private void insert(Contact contact) {
        String sql = "INSERT INTO contacts("
                + "user_id, username, display_name, remark, avatar_url, status, added_at, updated_at"
                + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindContact(statement, contact);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to insert contact", e);
        }
    }

    private boolean update(Contact contact) {
        String sql = "UPDATE contacts SET "
                + "username = ?, display_name = ?, remark = ?, avatar_url = ?, status = ?, added_at = ?, updated_at = ? "
                + "WHERE user_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, contact.username());
            statement.setString(2, contact.displayName());
            statement.setString(3, contact.remark());
            statement.setString(4, contact.avatarUrl());
            statement.setString(5, contact.status().name());
            statement.setLong(6, contact.addedAt());
            statement.setLong(7, contact.updatedAt());
            statement.setLong(8, contact.userId());
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update contact", e);
        }
    }

    private void bindContact(PreparedStatement statement, Contact contact) throws SQLException {
        statement.setLong(1, contact.userId());
        statement.setString(2, contact.username());
        statement.setString(3, contact.displayName());
        statement.setString(4, contact.remark());
        statement.setString(5, contact.avatarUrl());
        statement.setString(6, contact.status().name());
        statement.setLong(7, contact.addedAt());
        statement.setLong(8, contact.updatedAt());
    }

    private Contact mapContact(ResultSet resultSet) throws SQLException {
        return new Contact(
                resultSet.getLong("user_id"),
                resultSet.getString("username"),
                resultSet.getString("display_name"),
                resultSet.getString("remark"),
                resultSet.getString("avatar_url"),
                enumValue(ContactStatus.class, resultSet.getString("status"), ContactStatus.NORMAL),
                resultSet.getLong("added_at"),
                resultSet.getLong("updated_at")
        );
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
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
