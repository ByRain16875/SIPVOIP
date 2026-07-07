package org.pc.storage;

import org.pc.chat.ChatMessage;
import org.pc.chat.MessageStatus;
import org.pc.chat.MessageType;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class MessageDao {
    private final Connection connection;

    public MessageDao(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public void insert(ChatMessage message) {
        Objects.requireNonNull(message, "message");
        String messageId = stringField(message, "messageId");
        String clientMessageId = stringField(message, "clientMessageId");
        if (isBlank(messageId)) {
            messageId = clientMessageId;
        }
        if (isBlank(messageId)) {
            throw new IllegalArgumentException("messageId or clientMessageId is required");
        }

        String sql = "INSERT INTO messages("
                + "message_id, client_message_id, conversation_id, sender_id, sender_name, type, content, "
                + "attachment_id, local_path, remote_url, status, created_at, sent_at"
                + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, messageId);
            statement.setString(2, clientMessageId);
            statement.setString(3, stringField(message, "conversationId"));
            statement.setLong(4, longField(message, "senderId"));
            statement.setString(5, stringField(message, "senderName"));
            statement.setString(6, enumName(fieldValue(message, "type")));
            statement.setString(7, stringField(message, "content"));
            statement.setString(8, stringField(message, "attachmentId"));
            statement.setString(9, stringField(message, "localPath"));
            statement.setString(10, stringField(message, "remoteUrl"));
            statement.setString(11, enumName(fieldValue(message, "status")));
            statement.setLong(12, longField(message, "createdAt"));
            statement.setLong(13, longField(message, "sentAt"));
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to insert message", e);
        }
    }

    public void updateStatus(String messageId, MessageStatus status) {
        String sql = "UPDATE messages SET status = ? WHERE message_id = ? OR client_message_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, status == null ? null : status.name());
            statement.setString(2, messageId);
            statement.setString(3, messageId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update message status", e);
        }
    }

    public void updateServerId(String clientMessageId, String serverMessageId) {
        String sql = "UPDATE messages SET message_id = ? WHERE client_message_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, serverMessageId);
            statement.setString(2, clientMessageId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update server message id", e);
        }
    }

    public List<ChatMessage> findByConversationId(String conversationId, int limit, long beforeCreatedAt) {
        if (limit <= 0) {
            return List.of();
        }
        String sql = beforeCreatedAt > 0
                ? "SELECT * FROM messages WHERE conversation_id = ? AND created_at < ? ORDER BY created_at DESC LIMIT ?"
                : "SELECT * FROM messages WHERE conversation_id = ? ORDER BY created_at DESC LIMIT ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, conversationId);
            if (beforeCreatedAt > 0) {
                statement.setLong(2, beforeCreatedAt);
                statement.setInt(3, limit);
            } else {
                statement.setInt(2, limit);
            }
            try (ResultSet resultSet = statement.executeQuery()) {
                List<ChatMessage> messages = new ArrayList<>();
                while (resultSet.next()) {
                    messages.add(mapMessage(resultSet));
                }
                return messages;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find messages by conversation", e);
        }
    }

    public Optional<ChatMessage> findById(String messageId) {
        String sql = "SELECT * FROM messages WHERE message_id = ? OR client_message_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, messageId);
            statement.setString(2, messageId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapMessage(resultSet)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find message", e);
        }
    }

    public void deleteLocal(String messageId) {
        String sql = "DELETE FROM messages WHERE message_id = ? OR client_message_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, messageId);
            statement.setString(2, messageId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete local message", e);
        }
    }

    public void markConversationRead(String conversationId) {
        String sql = "UPDATE messages SET status = ? WHERE conversation_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, MessageStatus.READ.name());
            statement.setString(2, conversationId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to mark conversation messages as read", e);
        }
    }

    private ChatMessage mapMessage(ResultSet resultSet) throws SQLException {
        ChatMessage message = newInstance(ChatMessage.class);
        setField(message, "messageId", resultSet.getString("message_id"));
        setField(message, "clientMessageId", resultSet.getString("client_message_id"));
        setField(message, "conversationId", resultSet.getString("conversation_id"));
        setField(message, "senderId", resultSet.getLong("sender_id"));
        setField(message, "senderName", resultSet.getString("sender_name"));
        setField(message, "type", enumValue(MessageType.class, resultSet.getString("type")));
        setField(message, "content", resultSet.getString("content"));
        setField(message, "attachmentId", resultSet.getString("attachment_id"));
        setField(message, "localPath", resultSet.getString("local_path"));
        setField(message, "remoteUrl", resultSet.getString("remote_url"));
        setField(message, "status", enumValue(MessageStatus.class, resultSet.getString("status")));
        setField(message, "createdAt", resultSet.getLong("created_at"));
        setField(message, "sentAt", resultSet.getLong("sent_at"));
        return message;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String enumName(Object value) {
        return value instanceof Enum<?> enumValue ? enumValue.name() : null;
    }

    private static String stringField(Object target, String name) {
        Object value = fieldValue(target, name);
        return value == null ? null : value.toString();
    }

    private static long longField(Object target, String name) {
        Object value = fieldValue(target, name);
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static Object fieldValue(Object target, String name) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to read field: " + name, e);
        }
    }

    private static void setField(Object target, String name, Object value) {
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            field.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to set field: " + name, e);
        }
    }

    private static <T> T newInstance(Class<T> type) {
        try {
            Constructor<T> constructor = type.getDeclaredConstructor();
            constructor.setAccessible(true);
            return constructor.newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Failed to create " + type.getSimpleName(), e);
        }
    }

    private static <E extends Enum<E>> E enumValue(Class<E> enumType, String name) {
        return name == null || name.isBlank() ? null : Enum.valueOf(enumType, name);
    }
}
