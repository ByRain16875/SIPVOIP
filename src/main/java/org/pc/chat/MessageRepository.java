package org.pc.chat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.pc.storage.MessageDao;

public class MessageRepository {
    private final MessageDao messageDao;
    private final Map<String, ChatMessage> messages;

    public MessageRepository() {
        this(null);
    }

    public MessageRepository(MessageDao messageDao) {
        this.messageDao = messageDao;
        this.messages = new LinkedHashMap<>();
    }

    public void save(ChatMessage message) {
        Objects.requireNonNull(message, "message");
        if (messageDao != null) {
            findExistingKey(message).ifPresent(messageDao::deleteLocal);
            messageDao.insert(message);
            return;
        }
        messages.put(storageKey(message), message);
    }

    public List<ChatMessage> findByConversationId(String conversationId, int limit, long beforeCreatedAt) {
        requireText(conversationId, "conversationId");
        if (messageDao != null) {
            return messageDao.findByConversationId(conversationId, limit, beforeCreatedAt);
        }
        if (limit <= 0) {
            return List.of();
        }
        return messages.values().stream()
                .filter(message -> conversationId.equals(message.conversationId()))
                .filter(message -> beforeCreatedAt <= 0 || message.createdAt() < beforeCreatedAt)
                .sorted(Comparator.comparingLong(ChatMessage::createdAt).reversed())
                .limit(limit)
                .toList();
    }

    public Optional<ChatMessage> findById(String messageId) {
        requireText(messageId, "messageId");
        if (messageDao != null) {
            return messageDao.findById(messageId);
        }
        ChatMessage direct = messages.get(messageId);
        if (direct != null) {
            return Optional.of(direct);
        }
        return messages.values().stream()
                .filter(message -> messageId.equals(message.messageId()) || messageId.equals(message.clientMessageId()))
                .findFirst();
    }

    public void updateStatus(String messageId, MessageStatus status) {
        requireText(messageId, "messageId");
        Objects.requireNonNull(status, "status");
        if (messageDao != null) {
            messageDao.updateStatus(messageId, status);
            return;
        }
        findById(messageId).ifPresent(message -> replace(message, message.withStatus(status)));
    }

    public void updateServerId(String clientMessageId, String serverMessageId) {
        requireText(clientMessageId, "clientMessageId");
        requireText(serverMessageId, "serverMessageId");
        if (messageDao != null) {
            messageDao.updateServerId(clientMessageId, serverMessageId);
            return;
        }
        findById(clientMessageId).ifPresent(message -> replace(message, message.withServerId(serverMessageId)));
    }

    public void deleteLocal(String messageId) {
        requireText(messageId, "messageId");
        if (messageDao != null) {
            messageDao.deleteLocal(messageId);
            return;
        }
        findById(messageId).ifPresent(message -> messages.remove(storageKey(message)));
    }

    public void markConversationRead(String conversationId) {
        requireText(conversationId, "conversationId");
        if (messageDao != null) {
            messageDao.markConversationRead(conversationId);
            return;
        }
        List<ChatMessage> readMessages = new ArrayList<>();
        for (ChatMessage message : messages.values()) {
            if (conversationId.equals(message.conversationId())) {
                readMessages.add(message.withStatus(MessageStatus.READ));
            }
        }
        for (ChatMessage message : readMessages) {
            messages.put(storageKey(message), message);
        }
    }

    private void replace(ChatMessage oldMessage, ChatMessage newMessage) {
        messages.remove(storageKey(oldMessage));
        messages.put(storageKey(newMessage), newMessage);
    }

    private Optional<String> findExistingKey(ChatMessage message) {
        if (!isBlank(message.messageId()) && messageDao.findById(message.messageId()).isPresent()) {
            return Optional.of(message.messageId());
        }
        if (!isBlank(message.clientMessageId()) && messageDao.findById(message.clientMessageId()).isPresent()) {
            return Optional.of(message.clientMessageId());
        }
        return Optional.empty();
    }

    private static String storageKey(ChatMessage message) {
        if (!isBlank(message.messageId())) {
            return message.messageId();
        }
        if (!isBlank(message.clientMessageId())) {
            return message.clientMessageId();
        }
        throw new IllegalArgumentException("messageId or clientMessageId is required");
    }

    private static void requireText(String value, String name) {
        if (isBlank(value)) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
