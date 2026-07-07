package org.pc.chat;

import java.util.List;
import java.util.Objects;
import org.pc.websocket.RealtimeWebSocketClient;

public class ConversationService {
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;
    private final RealtimeWebSocketClient realtimeClient;

    public ConversationService() {
        this(new ConversationRepository(), new MessageRepository(), new RealtimeWebSocketClient());
    }

    public ConversationService(
            ConversationRepository conversationRepository,
            MessageRepository messageRepository,
            RealtimeWebSocketClient realtimeClient
    ) {
        this.conversationRepository = Objects.requireNonNull(conversationRepository, "conversationRepository");
        this.messageRepository = Objects.requireNonNull(messageRepository, "messageRepository");
        this.realtimeClient = Objects.requireNonNull(realtimeClient, "realtimeClient");
    }

    public Conversation getOrCreateSingleConversation(long targetUserId) {
        if (targetUserId <= 0) {
            throw new IllegalArgumentException("targetUserId must be positive");
        }
        long currentUserId = realtimeClient.session().userId();
        String conversationId = singleConversationId(currentUserId, targetUserId);
        return getOrCreateConversation(conversationId, ConversationType.SINGLE, "User " + targetUserId);
    }

    public Conversation getOrCreateGroupConversation(String groupId) {
        requireText(groupId, "groupId");
        return getOrCreateConversation(groupConversationId(groupId), ConversationType.GROUP, "Group " + groupId);
    }

    public List<Conversation> listConversations() {
        return conversationRepository.findAllOrderByUpdatedAt();
    }

    public void updateLastMessage(ChatMessage message) {
        Objects.requireNonNull(message, "message");
        Conversation conversation = ensureConversation(message.conversationId(), inferConversationType(message.conversationId()), message.conversationId());
        conversationRepository.save(conversation.withLastMessage(message));
    }

    public void pinConversation(String conversationId, boolean pinned) {
        Conversation conversation = requireConversation(conversationId);
        conversationRepository.save(conversation.withPinned(pinned));
    }

    public void muteConversation(String conversationId, boolean muted) {
        Conversation conversation = requireConversation(conversationId);
        conversationRepository.save(conversation.withMuted(muted));
    }

    public void removeConversation(String conversationId) {
        requireText(conversationId, "conversationId");
        conversationRepository.delete(conversationId);
    }

    public void updateConversationTitle(String conversationId, String title) {
        Conversation conversation = requireConversation(conversationId);
        conversationRepository.save(conversation.withTitle(title));
    }

    public void markAsRead(String conversationId) {
        Conversation conversation = requireConversation(conversationId);
        conversationRepository.save(conversation.markRead());
        messageRepository.markConversationRead(conversationId);
    }

    public void incrementUnreadCount(String conversationId) {
        Conversation conversation = ensureConversation(conversationId, inferConversationType(conversationId), conversationId);
        conversationRepository.save(conversation.withUnreadCount(conversation.unreadCount() + 1));
    }

    public Conversation ensureConversation(String conversationId, ConversationType type, String title) {
        requireText(conversationId, "conversationId");
        return getOrCreateConversation(conversationId, type == null ? ConversationType.SINGLE : type, title);
    }

    public ConversationRepository conversationRepository() {
        return conversationRepository;
    }

    public MessageRepository messageRepository() {
        return messageRepository;
    }

    public RealtimeWebSocketClient realtimeClient() {
        return realtimeClient;
    }

    private Conversation getOrCreateConversation(String conversationId, ConversationType type, String title) {
        return conversationRepository.findById(conversationId).orElseGet(() -> {
            Conversation conversation = new Conversation(
                    conversationId,
                    type,
                    isBlank(title) ? conversationId : title,
                    "",
                    null,
                    0,
                    false,
                    false,
                    System.currentTimeMillis()
            );
            conversationRepository.save(conversation);
            return conversation;
        });
    }

    private Conversation requireConversation(String conversationId) {
        requireText(conversationId, "conversationId");
        return conversationRepository.findById(conversationId)
                .orElseThrow(() -> new IllegalArgumentException("conversation not found: " + conversationId));
    }

    private static ConversationType inferConversationType(String conversationId) {
        return conversationId != null && conversationId.startsWith("group:") ? ConversationType.GROUP : ConversationType.SINGLE;
    }

    private static String singleConversationId(long currentUserId, long targetUserId) {
        if (currentUserId <= 0 || currentUserId == targetUserId) {
            return "single:" + targetUserId;
        }
        long firstUserId = Math.min(currentUserId, targetUserId);
        long secondUserId = Math.max(currentUserId, targetUserId);
        return "single:" + firstUserId + ":" + secondUserId;
    }

    private static String groupConversationId(String groupId) {
        return groupId.startsWith("group:") ? groupId : "group:" + groupId;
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
