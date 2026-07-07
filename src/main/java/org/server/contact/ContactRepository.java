package org.server.contact;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.pc.contact.Contact;
import org.pc.contact.ContactRequest;
import org.pc.contact.ContactRequestStatus;
import org.pc.contact.ContactStatus;

public class ContactRepository {
    private static final int DEFAULT_SEARCH_LIMIT = 20;

    private final String jdbcUrl;
    private final String dbUser;
    private final String dbPassword;

    public ContactRepository() {
        this(
                property("sipvoip.db.url", "SIPVOIP_DB_URL", "jdbc:mysql://localhost:3306/sipvoip?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&createDatabaseIfNotExist=true"),
                property("sipvoip.db.user", "SIPVOIP_DB_USER", "sipvoip"),
                property("sipvoip.db.password", "SIPVOIP_DB_PASSWORD", "123456")
        );
    }

    public ContactRepository(String jdbcUrl, String dbUser, String dbPassword) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        this.dbUser = Objects.requireNonNull(dbUser, "dbUser");
        this.dbPassword = Objects.requireNonNull(dbPassword, "dbPassword");
    }

    public void initSchema() throws SQLException {
        String requestsSql = """
                CREATE TABLE IF NOT EXISTS contact_requests (
                    request_id VARCHAR(128) PRIMARY KEY,
                    from_user_id BIGINT NOT NULL DEFAULT 0,
                    from_username VARCHAR(255),
                    to_user_id BIGINT NOT NULL DEFAULT 0,
                    target_username VARCHAR(255),
                    remark VARCHAR(1024),
                    status VARCHAR(32) NOT NULL,
                    created_at BIGINT NOT NULL DEFAULT 0,
                    handled_at BIGINT NOT NULL DEFAULT 0,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    KEY idx_contact_requests_to_status (to_user_id, status, created_at),
                    KEY idx_contact_requests_from_status (from_user_id, status, created_at),
                    KEY idx_contact_requests_target (target_username)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;
        String contactsSql = """
                CREATE TABLE IF NOT EXISTS contacts (
                    owner_user_id BIGINT NOT NULL,
                    user_id BIGINT NOT NULL,
                    username VARCHAR(255),
                    display_name VARCHAR(255),
                    remark VARCHAR(1024),
                    avatar_url VARCHAR(2048),
                    status VARCHAR(32) NOT NULL,
                    added_at BIGINT NOT NULL DEFAULT 0,
                    updated_at BIGINT NOT NULL DEFAULT 0,
                    updated_timestamp TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    PRIMARY KEY (owner_user_id, user_id),
                    KEY idx_contacts_owner_status_updated (owner_user_id, status, updated_at),
                    KEY idx_contacts_user (user_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;

        try (Connection connection = openConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(requestsSql);
            statement.execute(contactsSql);
        }
    }

    public ContactRequestRecord saveRequest(ContactRequest request, String targetUsername) {
        Objects.requireNonNull(request, "request");
        requireText(request.requestId(), "requestId");
        try (Connection connection = openConnection()) {
            upsertRequest(connection, request, targetUsername);
            return new ContactRequestRecord(request, normalize(targetUsername));
        } catch (SQLException exception) {
            throw new IllegalStateException("保存联系人申请失败: " + exception.getMessage(), exception);
        }
    }

    public Optional<ContactRequestRecord> findRequestById(String requestId) {
        requireText(requestId, "requestId");
        String sql = "SELECT * FROM contact_requests WHERE request_id = ?";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, requestId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapRequestRecord(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("查询联系人申请失败: " + exception.getMessage(), exception);
        }
    }

    public List<ContactRequestRecord> findPendingRequests(long toUserId) {
        if (toUserId <= 0) {
            return List.of();
        }
        String sql = """
                SELECT * FROM contact_requests
                WHERE to_user_id = ? AND status = ?
                ORDER BY created_at DESC
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, toUserId);
            statement.setString(2, ContactRequestStatus.PENDING.name());
            return mapRequestRecords(statement);
        } catch (SQLException exception) {
            throw new IllegalStateException("查询待处理联系人申请失败: " + exception.getMessage(), exception);
        }
    }

    public ContactRequestRecord updateRequestStatus(String requestId, ContactRequestStatus status, long handledAt) {
        Objects.requireNonNull(status, "status");
        ContactRequestRecord record = findRequestById(requestId)
                .orElseThrow(() -> new IllegalArgumentException("contact request not found: " + requestId));
        ContactRequest request = record.request();
        ContactRequest handled = new ContactRequest(
                request.requestId(),
                request.fromUserId(),
                request.fromUsername(),
                request.toUserId(),
                request.remark(),
                status,
                request.createdAt(),
                handledAt
        );
        return saveRequest(handled, record.targetUsername());
    }

    public AcceptedContacts acceptRequest(ContactRequest request, String targetUsername, long handledAt) {
        Objects.requireNonNull(request, "request");
        ContactRequest acceptedRequest = new ContactRequest(
                request.requestId(),
                request.fromUserId(),
                request.fromUsername(),
                request.toUserId(),
                request.remark(),
                ContactRequestStatus.ACCEPTED,
                request.createdAt(),
                handledAt
        );
        String normalizedTargetUsername = normalize(targetUsername);
        String toUsername = firstNonBlank(normalizedTargetUsername, findUsernameById(request.toUserId()).orElse("user" + request.toUserId()));
        String fromUsername = firstNonBlank(request.fromUsername(), findUsernameById(request.fromUserId()).orElse("user" + request.fromUserId()));
        Contact requesterSideContact = contact(request.toUserId(), toUsername, toUsername, request.remark(), ContactStatus.NORMAL, handledAt);
        Contact receiverSideContact = contact(request.fromUserId(), fromUsername, fromUsername, request.remark(), ContactStatus.NORMAL, handledAt);

        try (Connection connection = openConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                upsertRequest(connection, acceptedRequest, normalizedTargetUsername);
                upsertContact(connection, request.fromUserId(), requesterSideContact);
                upsertContact(connection, request.toUserId(), receiverSideContact);
                connection.commit();
            } catch (SQLException | RuntimeException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("同意联系人申请失败: " + exception.getMessage(), exception);
        }
        return new AcceptedContacts(acceptedRequest, requesterSideContact, receiverSideContact);
    }

    public ContactRequestRecord rejectRequest(ContactRequest request, String targetUsername, long handledAt) {
        Objects.requireNonNull(request, "request");
        ContactRequest rejectedRequest = new ContactRequest(
                request.requestId(),
                request.fromUserId(),
                request.fromUsername(),
                request.toUserId(),
                request.remark(),
                ContactRequestStatus.REJECTED,
                request.createdAt(),
                handledAt
        );
        return saveRequest(rejectedRequest, targetUsername);
    }

    public Contact saveContact(long ownerUserId, Contact contact) {
        Objects.requireNonNull(contact, "contact");
        if (ownerUserId <= 0) {
            throw new IllegalArgumentException("ownerUserId must be positive");
        }
        if (contact.userId() <= 0) {
            throw new IllegalArgumentException("contact userId must be positive");
        }
        try (Connection connection = openConnection()) {
            upsertContact(connection, ownerUserId, contact);
            return contact;
        } catch (SQLException exception) {
            throw new IllegalStateException("保存联系人失败: " + exception.getMessage(), exception);
        }
    }

    public Contact saveContact(long ownerUserId, long contactUserId, String username, String remark, ContactStatus status) {
        long now = System.currentTimeMillis();
        Contact contact = contact(contactUserId, username, username, remark, status, now);
        return saveContact(ownerUserId, contact);
    }

    public Optional<Contact> findContact(long ownerUserId, long contactUserId) {
        if (ownerUserId <= 0 || contactUserId <= 0) {
            return Optional.empty();
        }
        String sql = "SELECT * FROM contacts WHERE owner_user_id = ? AND user_id = ?";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, ownerUserId);
            statement.setLong(2, contactUserId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapContact(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("查询联系人失败: " + exception.getMessage(), exception);
        }
    }

    public List<Contact> findContacts(long ownerUserId) {
        if (ownerUserId <= 0) {
            return List.of();
        }
        String sql = """
                SELECT * FROM contacts
                WHERE owner_user_id = ?
                ORDER BY updated_at DESC, username ASC
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, ownerUserId);
            return mapContacts(statement);
        } catch (SQLException exception) {
            throw new IllegalStateException("查询联系人列表失败: " + exception.getMessage(), exception);
        }
    }

    public List<Contact> searchContacts(long ownerUserId, String keyword) {
        if (ownerUserId <= 0) {
            return List.of();
        }
        String sql = """
                SELECT * FROM contacts
                WHERE owner_user_id = ?
                  AND (LOWER(username) LIKE ? OR LOWER(display_name) LIKE ? OR LOWER(remark) LIKE ?)
                ORDER BY updated_at DESC, username ASC
                """;
        String pattern = "%" + normalize(keyword).toLowerCase() + "%";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, ownerUserId);
            statement.setString(2, pattern);
            statement.setString(3, pattern);
            statement.setString(4, pattern);
            return mapContacts(statement);
        } catch (SQLException exception) {
            throw new IllegalStateException("搜索联系人失败: " + exception.getMessage(), exception);
        }
    }

    public Contact updateRemark(long ownerUserId, long contactUserId, String remark) {
        Contact existing = findContact(ownerUserId, contactUserId)
                .orElseGet(() -> contact(contactUserId, findUsernameById(contactUserId).orElse("user" + contactUserId), "", remark, ContactStatus.NORMAL, System.currentTimeMillis()));
        Contact updated = new Contact(
                existing.userId(),
                existing.username(),
                existing.displayName(),
                remark,
                existing.avatarUrl(),
                existing.status(),
                existing.addedAt() > 0 ? existing.addedAt() : System.currentTimeMillis(),
                System.currentTimeMillis()
        );
        return saveContact(ownerUserId, updated);
    }

    public Contact updateStatus(long ownerUserId, long contactUserId, ContactStatus status) {
        Objects.requireNonNull(status, "status");
        Contact existing = findContact(ownerUserId, contactUserId)
                .orElseGet(() -> contact(contactUserId, findUsernameById(contactUserId).orElse("user" + contactUserId), "", "", status, System.currentTimeMillis()));
        Contact updated = new Contact(
                existing.userId(),
                existing.username(),
                existing.displayName(),
                existing.remark(),
                existing.avatarUrl(),
                status,
                existing.addedAt() > 0 ? existing.addedAt() : System.currentTimeMillis(),
                System.currentTimeMillis()
        );
        return saveContact(ownerUserId, updated);
    }

    public Optional<UserRecord> findUserByUsername(String username) {
        if (isBlank(username)) {
            return Optional.empty();
        }
        String sql = "SELECT id, username FROM users WHERE LOWER(username) = ? LIMIT 1";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username.trim().toLowerCase());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapUser(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("查询用户失败: " + exception.getMessage(), exception);
        }
    }

    public Optional<UserRecord> findUserById(long userId) {
        if (userId <= 0) {
            return Optional.empty();
        }
        String sql = "SELECT id, username FROM users WHERE id = ? LIMIT 1";
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapUser(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("查询用户失败: " + exception.getMessage(), exception);
        }
    }

    public Optional<String> findUsernameById(long userId) {
        return findUserById(userId).map(UserRecord::username);
    }

    public List<Contact> searchUsers(String keyword) {
        return searchUsers(keyword, 0L, DEFAULT_SEARCH_LIMIT);
    }

    public List<Contact> searchUsers(String keyword, long excludedUserId, int limit) {
        String normalizedKeyword = normalize(keyword).trim().toLowerCase();
        int normalizedLimit = limit <= 0 ? DEFAULT_SEARCH_LIMIT : limit;
        String sql = """
                SELECT id, username FROM users
                WHERE (? = '' OR LOWER(username) LIKE ?)
                  AND (? <= 0 OR id <> ?)
                ORDER BY username ASC
                LIMIT ?
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, normalizedKeyword);
            statement.setString(2, "%" + normalizedKeyword + "%");
            statement.setLong(3, excludedUserId);
            statement.setLong(4, excludedUserId);
            statement.setInt(5, normalizedLimit);
            List<Contact> contacts = new ArrayList<>();
            long now = System.currentTimeMillis();
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    UserRecord user = mapUser(resultSet);
                    contacts.add(contact(user.userId(), user.username(), user.username(), "", ContactStatus.NORMAL, now));
                }
            }
            return contacts;
        } catch (SQLException exception) {
            throw new IllegalStateException("搜索用户失败: " + exception.getMessage(), exception);
        }
    }

    private void upsertRequest(Connection connection, ContactRequest request, String targetUsername) throws SQLException {
        String sql = """
                INSERT INTO contact_requests (
                    request_id, from_user_id, from_username, to_user_id, target_username, remark, status, created_at, handled_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    from_user_id = VALUES(from_user_id),
                    from_username = VALUES(from_username),
                    to_user_id = VALUES(to_user_id),
                    target_username = VALUES(target_username),
                    remark = VALUES(remark),
                    status = VALUES(status),
                    created_at = VALUES(created_at),
                    handled_at = VALUES(handled_at)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, request.requestId());
            statement.setLong(2, request.fromUserId());
            statement.setString(3, request.fromUsername());
            statement.setLong(4, request.toUserId());
            statement.setString(5, normalize(targetUsername));
            statement.setString(6, request.remark());
            statement.setString(7, request.status().name());
            statement.setLong(8, request.createdAt());
            statement.setLong(9, request.handledAt());
            statement.executeUpdate();
        }
    }

    private void upsertContact(Connection connection, long ownerUserId, Contact contact) throws SQLException {
        String sql = """
                INSERT INTO contacts (
                    owner_user_id, user_id, username, display_name, remark, avatar_url, status, added_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    username = VALUES(username),
                    display_name = VALUES(display_name),
                    remark = VALUES(remark),
                    avatar_url = VALUES(avatar_url),
                    status = VALUES(status),
                    added_at = CASE WHEN added_at = 0 THEN VALUES(added_at) ELSE added_at END,
                    updated_at = VALUES(updated_at)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, ownerUserId);
            statement.setLong(2, contact.userId());
            statement.setString(3, contact.username());
            statement.setString(4, contact.displayName());
            statement.setString(5, contact.remark());
            statement.setString(6, contact.avatarUrl());
            statement.setString(7, contact.status().name());
            statement.setLong(8, contact.addedAt());
            statement.setLong(9, contact.updatedAt());
            statement.executeUpdate();
        }
    }

    private List<ContactRequestRecord> mapRequestRecords(PreparedStatement statement) throws SQLException {
        List<ContactRequestRecord> requests = new ArrayList<>();
        try (ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                requests.add(mapRequestRecord(resultSet));
            }
        }
        return requests;
    }

    private ContactRequestRecord mapRequestRecord(ResultSet resultSet) throws SQLException {
        ContactRequest request = new ContactRequest(
                resultSet.getString("request_id"),
                resultSet.getLong("from_user_id"),
                resultSet.getString("from_username"),
                resultSet.getLong("to_user_id"),
                resultSet.getString("remark"),
                enumValue(ContactRequestStatus.class, resultSet.getString("status"), ContactRequestStatus.PENDING),
                resultSet.getLong("created_at"),
                resultSet.getLong("handled_at")
        );
        return new ContactRequestRecord(request, resultSet.getString("target_username"));
    }

    private List<Contact> mapContacts(PreparedStatement statement) throws SQLException {
        List<Contact> contacts = new ArrayList<>();
        try (ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                contacts.add(mapContact(resultSet));
            }
        }
        return contacts;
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

    private UserRecord mapUser(ResultSet resultSet) throws SQLException {
        return new UserRecord(resultSet.getLong("id"), normalize(resultSet.getString("username")));
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, dbUser, dbPassword);
    }

    private static Contact contact(long userId, String username, String displayName, String remark, ContactStatus status, long timestamp) {
        return new Contact(userId, username, displayName, remark, "", status, timestamp, timestamp);
    }

    private static <E extends Enum<E>> E enumValue(Class<E> enumType, String value, E defaultValue) {
        if (isBlank(value)) {
            return defaultValue;
        }
        try {
            return Enum.valueOf(enumType, value.trim().toUpperCase());
        } catch (IllegalArgumentException exception) {
            return defaultValue;
        }
    }

    private static void requireText(String value, String name) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }

    private static String firstNonBlank(String first, String second) {
        return isBlank(first) ? normalize(second) : first;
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

    public record ContactRequestRecord(ContactRequest request, String targetUsername) {
        public ContactRequestRecord {
            Objects.requireNonNull(request, "request");
            targetUsername = normalize(targetUsername);
        }
    }

    public record AcceptedContacts(ContactRequest request, Contact requesterSideContact, Contact receiverSideContact) {
        public AcceptedContacts {
            Objects.requireNonNull(request, "request");
            Objects.requireNonNull(requesterSideContact, "requesterSideContact");
            Objects.requireNonNull(receiverSideContact, "receiverSideContact");
        }
    }

    public record UserRecord(long userId, String username) {
        public UserRecord {
            username = normalize(username);
        }
    }
}
