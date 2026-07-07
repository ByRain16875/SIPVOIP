package org.server.chat;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.common.chat.ChatProtocol;
import org.pc.chat.ChatMessage;
import org.pc.chat.MessageStatus;
import org.pc.chat.MessageType;

public class ChatRepository {
    private final String jdbcUrl;
    private final String dbUser;
    private final String dbPassword;

    public ChatRepository() {
        this(
                property("sipvoip.db.url", "SIPVOIP_DB_URL", "jdbc:mysql://localhost:3306/sipvoip?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai&createDatabaseIfNotExist=true"),
                property("sipvoip.db.user", "SIPVOIP_DB_USER", "sipvoip"),
                property("sipvoip.db.password", "SIPVOIP_DB_PASSWORD", "123456")
        );
    }

    public ChatRepository(String jdbcUrl, String dbUser, String dbPassword) {
        this.jdbcUrl = Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        this.dbUser = Objects.requireNonNull(dbUser, "dbUser");
        this.dbPassword = Objects.requireNonNull(dbPassword, "dbPassword");
    }

    public void initSchema() throws SQLException {
        String messagesSql = """
                CREATE TABLE IF NOT EXISTS chat_messages (
                    message_id VARCHAR(128) PRIMARY KEY,
                    client_message_id VARCHAR(128),
                    conversation_id VARCHAR(128) NOT NULL,
                    group_id VARCHAR(128),
                    sender_id BIGINT NOT NULL DEFAULT 0,
                    sender_name VARCHAR(255),
                    type VARCHAR(32) NOT NULL,
                    content TEXT,
                    attachment_id VARCHAR(128),
                    local_path VARCHAR(1024),
                    remote_url VARCHAR(2048),
                    status VARCHAR(32) NOT NULL,
                    created_at BIGINT NOT NULL DEFAULT 0,
                    sent_at BIGINT NOT NULL DEFAULT 0,
                    revoked_at BIGINT NOT NULL DEFAULT 0,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    KEY idx_chat_messages_conversation_sent (conversation_id, sent_at),
                    KEY idx_chat_messages_sender_sent (sender_id, sent_at),
                    KEY idx_chat_messages_client (client_message_id),
                    KEY idx_chat_messages_group_sent (group_id, sent_at)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;
        String recipientsSql = """
                CREATE TABLE IF NOT EXISTS chat_message_recipients (
                    message_id VARCHAR(128) NOT NULL,
                    user_id BIGINT NOT NULL,
                    delivered_at BIGINT NOT NULL DEFAULT 0,
                    read_at BIGINT NOT NULL DEFAULT 0,
                    PRIMARY KEY (message_id, user_id),
                    KEY idx_chat_recipients_user_delivery (user_id, delivered_at),
                    CONSTRAINT fk_chat_recipients_message FOREIGN KEY (message_id) REFERENCES chat_messages(message_id) ON DELETE CASCADE
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;
        String readsSql = """
                CREATE TABLE IF NOT EXISTS chat_conversation_reads (
                    conversation_id VARCHAR(128) NOT NULL,
                    user_id BIGINT NOT NULL,
                    read_at BIGINT NOT NULL,
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
                    PRIMARY KEY (conversation_id, user_id)
                ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4
                """;

        try (Connection connection = openConnection();
             Statement statement = connection.createStatement()) {
            statement.execute(messagesSql);
            statement.execute(recipientsSql);
            statement.execute(readsSql);
        }
    }

    public ChatMessage saveMessage(ChatMessage message) {
        return saveMessage(message, List.of());
    }

    public ChatMessage saveMessage(ChatMessage message, Collection<Long> recipientIds) {
        Objects.requireNonNull(message, "message");
        requireText(message.messageId(), "messageId");
        requireText(message.conversationId(), "conversationId");

        try (Connection connection = openConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                upsertMessage(connection, message);
                upsertRecipients(connection, message.messageId(), recipientIds);
                connection.commit();
                return message;
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("保存聊天消息失败: " + exception.getMessage(), exception);
        }
    }

    public Optional<ChatMessage> findById(String messageId) {
        requireText(messageId, "messageId");
        String sql = """
                SELECT message_id, client_message_id, conversation_id, sender_id, sender_name, type, content,
                       attachment_id, local_path, remote_url, status, created_at, sent_at
                FROM chat_messages
                WHERE message_id = ? OR client_message_id = ?
                ORDER BY sent_at DESC
                LIMIT 1
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, messageId);
            statement.setString(2, messageId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapMessage(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("查询聊天消息失败: " + exception.getMessage(), exception);
        }
    }

    public Optional<ChatMessage> findByClientMessageId(String clientMessageId, long senderId) {
        requireText(clientMessageId, "clientMessageId");
        String sql = """
                SELECT message_id, client_message_id, conversation_id, sender_id, sender_name, type, content,
                       attachment_id, local_path, remote_url, status, created_at, sent_at
                FROM chat_messages
                WHERE client_message_id = ? AND (? <= 0 OR sender_id = ?)
                ORDER BY sent_at DESC
                LIMIT 1
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, clientMessageId);
            statement.setLong(2, senderId);
            statement.setLong(3, senderId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapMessage(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("查询客户端消息失败: " + exception.getMessage(), exception);
        }
    }

    public List<ChatMessage> findByConversationId(String conversationId, int limit, long beforeSentAt) {
        requireText(conversationId, "conversationId");
        if (limit <= 0) {
            return List.of();
        }

        String sql = """
                SELECT message_id, client_message_id, conversation_id, sender_id, sender_name, type, content,
                       attachment_id, local_path, remote_url, status, created_at, sent_at
                FROM chat_messages
                WHERE conversation_id = ? AND (? <= 0 OR sent_at < ?)
                ORDER BY sent_at DESC
                LIMIT ?
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, conversationId);
            statement.setLong(2, beforeSentAt);
            statement.setLong(3, beforeSentAt);
            statement.setInt(4, limit);
            return mapMessages(statement);
        } catch (SQLException exception) {
            throw new IllegalStateException("查询会话消息失败: " + exception.getMessage(), exception);
        }
    }

    public List<ChatMessage> findUndeliveredMessages(long userId, int limit) {
        if (userId <= 0 || limit <= 0) {
            return List.of();
        }

        String sql = """
                SELECT m.message_id, m.client_message_id, m.conversation_id, m.sender_id, m.sender_name, m.type,
                       m.content, m.attachment_id, m.local_path, m.remote_url, m.status, m.created_at, m.sent_at
                FROM chat_messages m
                JOIN chat_message_recipients r ON r.message_id = m.message_id
                WHERE r.user_id = ? AND r.delivered_at = 0 AND m.sender_id <> ?
                ORDER BY m.sent_at ASC
                LIMIT ?
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setLong(2, userId);
            statement.setInt(3, limit);
            return mapMessages(statement);
        } catch (SQLException exception) {
            throw new IllegalStateException("查询未送达消息失败: " + exception.getMessage(), exception);
        }
    }

    public void markDelivered(String messageId, long userId) {
        requireText(messageId, "messageId");
        if (userId <= 0) {
            return;
        }

        String sql = """
                UPDATE chat_message_recipients
                SET delivered_at = CASE WHEN delivered_at = 0 THEN ? ELSE delivered_at END
                WHERE message_id = ? AND user_id = ?
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, System.currentTimeMillis());
            statement.setString(2, messageId);
            statement.setLong(3, userId);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new IllegalStateException("更新消息送达状态失败: " + exception.getMessage(), exception);
        }
    }

    public void markConversationRead(String payload, long readerId) {
        Map<String, String> values = ChatProtocol.parse(payload);
        String conversationId = values.get(ChatProtocol.FIELD_CONVERSATION_ID);
        long readAt = parseLong(values.get(ChatProtocol.FIELD_READ_AT), System.currentTimeMillis());
        markConversationRead(conversationId, readerId, readAt);
    }

    public void markConversationRead(String conversationId, long readerId, long readAt) {
        requireText(conversationId, "conversationId");
        if (readerId <= 0) {
            return;
        }

        String readSql = """
                INSERT INTO chat_conversation_reads (conversation_id, user_id, read_at)
                VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE read_at = GREATEST(read_at, VALUES(read_at))
                """;
        String recipientSql = """
                UPDATE chat_message_recipients r
                JOIN chat_messages m ON m.message_id = r.message_id
                SET r.read_at = CASE WHEN r.read_at = 0 OR r.read_at < ? THEN ? ELSE r.read_at END,
                    r.delivered_at = CASE WHEN r.delivered_at = 0 THEN ? ELSE r.delivered_at END
                WHERE r.user_id = ? AND m.conversation_id = ? AND m.sent_at <= ?
                """;

        try (Connection connection = openConnection()) {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (PreparedStatement readStatement = connection.prepareStatement(readSql);
                 PreparedStatement recipientStatement = connection.prepareStatement(recipientSql)) {
                readStatement.setString(1, conversationId);
                readStatement.setLong(2, readerId);
                readStatement.setLong(3, readAt);
                readStatement.executeUpdate();

                recipientStatement.setLong(1, readAt);
                recipientStatement.setLong(2, readAt);
                recipientStatement.setLong(3, readAt);
                recipientStatement.setLong(4, readerId);
                recipientStatement.setString(5, conversationId);
                recipientStatement.setLong(6, readAt);
                recipientStatement.executeUpdate();
                connection.commit();
            } catch (SQLException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        } catch (SQLException exception) {
            throw new IllegalStateException("更新会话已读状态失败: " + exception.getMessage(), exception);
        }
    }

    public Optional<ChatMessage> revokeMessage(String payload) {
        Map<String, String> values = ChatProtocol.parse(payload);
        return revokeMessage(
                values.get(ChatProtocol.FIELD_MESSAGE_ID),
                values.get(ChatProtocol.FIELD_CLIENT_MESSAGE_ID),
                values.get(ChatProtocol.FIELD_CONVERSATION_ID)
        );
    }

    public Optional<ChatMessage> revokeMessage(String messageId, String clientMessageId, String conversationId) {
        if (isBlank(messageId) && isBlank(clientMessageId)) {
            return Optional.empty();
        }

        String sql = """
                UPDATE chat_messages
                SET status = ?, revoked_at = ?, content = ''
                WHERE (message_id = ? OR client_message_id = ?) AND (? = '' OR conversation_id = ?)
                """;
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            String lookupId = firstNonBlank(messageId, clientMessageId);
            statement.setString(1, MessageStatus.REVOKED.name());
            statement.setLong(2, System.currentTimeMillis());
            statement.setString(3, lookupId);
            statement.setString(4, lookupId);
            statement.setString(5, normalize(conversationId));
            statement.setString(6, normalize(conversationId));
            int updated = statement.executeUpdate();
            if (updated <= 0) {
                return Optional.empty();
            }
            return findById(lookupId);
        } catch (SQLException exception) {
            throw new IllegalStateException("撤回聊天消息失败: " + exception.getMessage(), exception);
        }
    }

    private void upsertMessage(Connection connection, ChatMessage message) throws SQLException {
        String sql = """
                INSERT INTO chat_messages (
                    message_id, client_message_id, conversation_id, group_id, sender_id, sender_name, type, content,
                    attachment_id, local_path, remote_url, status, created_at, sent_at, revoked_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    client_message_id = VALUES(client_message_id),
                    conversation_id = VALUES(conversation_id),
                    group_id = VALUES(group_id),
                    sender_id = VALUES(sender_id),
                    sender_name = VALUES(sender_name),
                    type = VALUES(type),
                    content = VALUES(content),
                    attachment_id = VALUES(attachment_id),
                    local_path = VALUES(local_path),
                    remote_url = VALUES(remote_url),
                    status = VALUES(status),
                    created_at = VALUES(created_at),
                    sent_at = VALUES(sent_at)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindMessage(statement, message);
            statement.executeUpdate();
        }
    }

    private void upsertRecipients(Connection connection, String messageId, Collection<Long> recipientIds) throws SQLException {
        Set<Long> normalizedRecipients = normalizeRecipients(recipientIds);
        if (normalizedRecipients.isEmpty()) {
            return;
        }

        String sql = """
                INSERT INTO chat_message_recipients (message_id, user_id)
                VALUES (?, ?)
                ON DUPLICATE KEY UPDATE user_id = VALUES(user_id)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (long userId : normalizedRecipients) {
                statement.setString(1, messageId);
                statement.setLong(2, userId);
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    private void bindMessage(PreparedStatement statement, ChatMessage message) throws SQLException {
        statement.setString(1, message.messageId());
        statement.setString(2, emptyToNull(message.clientMessageId()));
        statement.setString(3, message.conversationId());
        statement.setString(4, emptyToNull(ChatProtocol.extractGroupId(message.conversationId())));
        statement.setLong(5, message.senderId());
        statement.setString(6, emptyToNull(message.senderName()));
        statement.setString(7, message.type().name());
        statement.setString(8, message.content());
        statement.setString(9, emptyToNull(message.attachmentId()));
        statement.setString(10, emptyToNull(message.localPath()));
        statement.setString(11, emptyToNull(message.remoteUrl()));
        statement.setString(12, message.status().name());
        statement.setLong(13, message.createdAt());
        statement.setLong(14, message.sentAt());
        statement.setLong(15, message.status() == MessageStatus.REVOKED ? System.currentTimeMillis() : 0L);
    }

    private List<ChatMessage> mapMessages(PreparedStatement statement) throws SQLException {
        List<ChatMessage> messages = new ArrayList<>();
        try (ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                messages.add(mapMessage(resultSet));
            }
        }
        return messages;
    }

    private ChatMessage mapMessage(ResultSet resultSet) throws SQLException {
        return new ChatMessage(
                resultSet.getString("message_id"),
                normalize(resultSet.getString("client_message_id")),
                resultSet.getString("conversation_id"),
                resultSet.getLong("sender_id"),
                normalize(resultSet.getString("sender_name")),
                enumValue(MessageType.class, resultSet.getString("type"), MessageType.TEXT),
                normalize(resultSet.getString("content")),
                normalize(resultSet.getString("attachment_id")),
                normalize(resultSet.getString("local_path")),
                normalize(resultSet.getString("remote_url")),
                enumValue(MessageStatus.class, resultSet.getString("status"), MessageStatus.SENT),
                resultSet.getLong("created_at"),
                resultSet.getLong("sent_at")
        );
    }

    private Connection openConnection() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, dbUser, dbPassword);
    }

    private static Set<Long> normalizeRecipients(Collection<Long> recipientIds) {
        if (recipientIds == null || recipientIds.isEmpty()) {
            return Set.of();
        }
        Set<Long> normalized = new LinkedHashSet<>();
        for (Long userId : recipientIds) {
            if (userId != null && userId > 0) {
                normalized.add(userId);
            }
        }
        return normalized;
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

    private static long parseLong(String value, long defaultValue) {
        if (isBlank(value)) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value.trim());
        } catch (NumberFormatException exception) {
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

    private static String emptyToNull(String value) {
        return isBlank(value) ? null : value;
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
