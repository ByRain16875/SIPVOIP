package org.pc.storage;

import org.pc.chat.ChatMessage;
import org.pc.chat.Conversation;
import org.pc.chat.ConversationType;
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

public class ConversationDao {
    private final Connection connection;

    public ConversationDao(Connection connection) {
        this.connection = Objects.requireNonNull(connection, "connection");
    }

    public void upsert(Conversation conversation) {
        Objects.requireNonNull(conversation, "conversation");
        if (!updateConversation(conversation)) {
            insertConversation(conversation);
        }
    }

    public Optional<Conversation> findById(String conversationId) {
        String sql = "SELECT * FROM conversations WHERE conversation_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, conversationId);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapConversation(resultSet)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find conversation", e);
        }
    }

    public List<Conversation> findAllOrderByUpdatedAt() {
        String sql = "SELECT * FROM conversations ORDER BY pinned DESC, updated_at DESC";
        try (PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet resultSet = statement.executeQuery()) {
            List<Conversation> conversations = new ArrayList<>();
            while (resultSet.next()) {
                conversations.add(mapConversation(resultSet));
            }
            return conversations;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to find conversations", e);
        }
    }

    public void updateUnreadCount(String conversationId, int unreadCount) {
        String sql = "UPDATE conversations SET unread_count = ? WHERE conversation_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, unreadCount);
            statement.setString(2, conversationId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update unread count", e);
        }
    }

    public void updateLastMessage(String conversationId, ChatMessage lastMessage) {
        String sql = "UPDATE conversations SET "
                + "last_message_id = ?, last_message_client_id = ?, last_message_sender_id = ?, "
                + "last_message_sender_name = ?, last_message_type = ?, last_message_content = ?, "
                + "last_message_attachment_id = ?, last_message_local_path = ?, last_message_remote_url = ?, "
                + "last_message_status = ?, last_message_created_at = ?, last_message_sent_at = ?, updated_at = ? "
                + "WHERE conversation_id = ?";
        long createdAt = lastMessage == null ? 0L : longField(lastMessage, "createdAt");
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindLastMessage(statement, lastMessage, 1);
            statement.setLong(13, createdAt);
            statement.setString(14, conversationId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update last message", e);
        }
    }

    public void delete(String conversationId) {
        String sql = "DELETE FROM conversations WHERE conversation_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, conversationId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to delete conversation", e);
        }
    }

    private void insertConversation(Conversation conversation) {
        String sql = "INSERT INTO conversations("
                + "conversation_id, type, title, avatar_url, unread_count, pinned, muted, updated_at, "
                + "last_message_id, last_message_client_id, last_message_sender_id, last_message_sender_name, "
                + "last_message_type, last_message_content, last_message_attachment_id, last_message_local_path, "
                + "last_message_remote_url, last_message_status, last_message_created_at, last_message_sent_at"
                + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bindConversation(statement, conversation);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to insert conversation", e);
        }
    }

    private boolean updateConversation(Conversation conversation) {
        String sql = "UPDATE conversations SET "
                + "type = ?, title = ?, avatar_url = ?, unread_count = ?, pinned = ?, muted = ?, updated_at = ?, "
                + "last_message_id = ?, last_message_client_id = ?, last_message_sender_id = ?, last_message_sender_name = ?, "
                + "last_message_type = ?, last_message_content = ?, last_message_attachment_id = ?, last_message_local_path = ?, "
                + "last_message_remote_url = ?, last_message_status = ?, last_message_created_at = ?, last_message_sent_at = ? "
                + "WHERE conversation_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, enumName(fieldValue(conversation, "type")));
            statement.setString(2, stringField(conversation, "title"));
            statement.setString(3, stringField(conversation, "avatarUrl"));
            statement.setInt(4, intField(conversation, "unreadCount"));
            statement.setInt(5, booleanField(conversation, "pinned") ? 1 : 0);
            statement.setInt(6, booleanField(conversation, "muted") ? 1 : 0);
            statement.setLong(7, longField(conversation, "updatedAt"));
            bindLastMessage(statement, (ChatMessage) fieldValue(conversation, "lastMessage"), 8);
            statement.setString(20, stringField(conversation, "conversationId"));
            return statement.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new IllegalStateException("Failed to update conversation", e);
        }
    }

    private void bindConversation(PreparedStatement statement, Conversation conversation) throws SQLException {
        statement.setString(1, stringField(conversation, "conversationId"));
        statement.setString(2, enumName(fieldValue(conversation, "type")));
        statement.setString(3, stringField(conversation, "title"));
        statement.setString(4, stringField(conversation, "avatarUrl"));
        statement.setInt(5, intField(conversation, "unreadCount"));
        statement.setInt(6, booleanField(conversation, "pinned") ? 1 : 0);
        statement.setInt(7, booleanField(conversation, "muted") ? 1 : 0);
        statement.setLong(8, longField(conversation, "updatedAt"));
        bindLastMessage(statement, (ChatMessage) fieldValue(conversation, "lastMessage"), 9);
    }

    private void bindLastMessage(PreparedStatement statement, ChatMessage message, int startIndex) throws SQLException {
        statement.setString(startIndex, message == null ? null : stringField(message, "messageId"));
        statement.setString(startIndex + 1, message == null ? null : stringField(message, "clientMessageId"));
        statement.setLong(startIndex + 2, message == null ? 0L : longField(message, "senderId"));
        statement.setString(startIndex + 3, message == null ? null : stringField(message, "senderName"));
        statement.setString(startIndex + 4, message == null ? null : enumName(fieldValue(message, "type")));
        statement.setString(startIndex + 5, message == null ? null : stringField(message, "content"));
        statement.setString(startIndex + 6, message == null ? null : stringField(message, "attachmentId"));
        statement.setString(startIndex + 7, message == null ? null : stringField(message, "localPath"));
        statement.setString(startIndex + 8, message == null ? null : stringField(message, "remoteUrl"));
        statement.setString(startIndex + 9, message == null ? null : enumName(fieldValue(message, "status")));
        statement.setLong(startIndex + 10, message == null ? 0L : longField(message, "createdAt"));
        statement.setLong(startIndex + 11, message == null ? 0L : longField(message, "sentAt"));
    }

    private Conversation mapConversation(ResultSet resultSet) throws SQLException {
        Conversation conversation = newInstance(Conversation.class);
        setField(conversation, "conversationId", resultSet.getString("conversation_id"));
        setField(conversation, "type", enumValue(ConversationType.class, resultSet.getString("type")));
        setField(conversation, "title", resultSet.getString("title"));
        setField(conversation, "avatarUrl", resultSet.getString("avatar_url"));
        setField(conversation, "lastMessage", mapLastMessage(resultSet));
        setField(conversation, "unreadCount", resultSet.getInt("unread_count"));
        setField(conversation, "pinned", resultSet.getInt("pinned") != 0);
        setField(conversation, "muted", resultSet.getInt("muted") != 0);
        setField(conversation, "updatedAt", resultSet.getLong("updated_at"));
        return conversation;
    }

    private ChatMessage mapLastMessage(ResultSet resultSet) throws SQLException {
        String messageId = resultSet.getString("last_message_id");
        String clientMessageId = resultSet.getString("last_message_client_id");
        String content = resultSet.getString("last_message_content");
        if (messageId == null && clientMessageId == null && content == null) {
            return null;
        }
        ChatMessage message = newInstance(ChatMessage.class);
        setField(message, "messageId", messageId);
        setField(message, "clientMessageId", clientMessageId);
        setField(message, "senderId", resultSet.getLong("last_message_sender_id"));
        setField(message, "senderName", resultSet.getString("last_message_sender_name"));
        setField(message, "type", enumValue(MessageType.class, resultSet.getString("last_message_type")));
        setField(message, "content", content);
        setField(message, "attachmentId", resultSet.getString("last_message_attachment_id"));
        setField(message, "localPath", resultSet.getString("last_message_local_path"));
        setField(message, "remoteUrl", resultSet.getString("last_message_remote_url"));
        setField(message, "status", enumValue(MessageStatus.class, resultSet.getString("last_message_status")));
        setField(message, "createdAt", resultSet.getLong("last_message_created_at"));
        setField(message, "sentAt", resultSet.getLong("last_message_sent_at"));
        return message;
    }

    private static String enumName(Object value) {
        return value instanceof Enum<?> enumValue ? enumValue.name() : null;
    }

    private static String stringField(Object target, String name) {
        Object value = fieldValue(target, name);
        return value == null ? null : value.toString();
    }

    private static int intField(Object target, String name) {
        Object value = fieldValue(target, name);
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static long longField(Object target, String name) {
        Object value = fieldValue(target, name);
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static boolean booleanField(Object target, String name) {
        Object value = fieldValue(target, name);
        return value instanceof Boolean bool && bool;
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
