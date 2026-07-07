package org.pc.chat;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.pc.storage.ConversationDao;

public class ConversationRepository {
    private final ConversationDao conversationDao;
    private final Map<String, Conversation> conversations;

    public ConversationRepository() {
        this(null);
    }

    public ConversationRepository(ConversationDao conversationDao) {
        this.conversationDao = conversationDao;
        this.conversations = new LinkedHashMap<>();
    }

    public void save(Conversation conversation) {
        Objects.requireNonNull(conversation, "conversation");
        if (conversationDao != null) {
            conversationDao.upsert(conversation);
            return;
        }
        conversations.put(conversation.conversationId(), conversation);
    }

    public Optional<Conversation> findById(String conversationId) {
        requireText(conversationId, "conversationId");
        if (conversationDao != null) {
            return conversationDao.findById(conversationId);
        }
        return Optional.ofNullable(conversations.get(conversationId));
    }

    public List<Conversation> findAllOrderByUpdatedAt() {
        if (conversationDao != null) {
            return conversationDao.findAllOrderByUpdatedAt();
        }
        return conversations.values().stream()
                .sorted(Comparator.comparing(Conversation::pinned).reversed()
                        .thenComparing(Comparator.comparingLong(Conversation::updatedAt).reversed()))
                .toList();
    }

    public void updateUnreadCount(String conversationId, int unreadCount) {
        requireText(conversationId, "conversationId");
        if (conversationDao != null) {
            conversationDao.updateUnreadCount(conversationId, Math.max(unreadCount, 0));
            return;
        }
        findById(conversationId).ifPresent(conversation -> save(conversation.withUnreadCount(unreadCount)));
    }

    public void updateLastMessage(String conversationId, ChatMessage lastMessage) {
        requireText(conversationId, "conversationId");
        if (conversationDao != null) {
            conversationDao.updateLastMessage(conversationId, lastMessage);
            return;
        }
        findById(conversationId).ifPresent(conversation -> save(conversation.withLastMessage(lastMessage)));
    }

    public void delete(String conversationId) {
        requireText(conversationId, "conversationId");
        if (conversationDao != null) {
            conversationDao.delete(conversationId);
            return;
        }
        conversations.remove(conversationId);
    }

    private static void requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
    }
}
