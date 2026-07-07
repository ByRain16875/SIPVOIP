package org.pc.chat;

import java.util.Objects;

public class Conversation {
    private String conversationId;
    private ConversationType type;
    private String title;
    private String avatarUrl;
    private ChatMessage lastMessage;
    private int unreadCount;
    private boolean pinned;
    private boolean muted;
    private long updatedAt;

    public Conversation() {
        this.conversationId = "";
        this.type = ConversationType.SINGLE;
        this.title = "";
        this.avatarUrl = "";
    }

    public Conversation(
            String conversationId,
            ConversationType type,
            String title,
            String avatarUrl,
            ChatMessage lastMessage,
            int unreadCount,
            boolean pinned,
            boolean muted,
            long updatedAt
    ) {
        this.conversationId = requireText(conversationId, "conversationId");
        this.type = Objects.requireNonNull(type, "type");
        this.title = normalize(title);
        this.avatarUrl = normalize(avatarUrl);
        this.lastMessage = lastMessage;
        this.unreadCount = Math.max(unreadCount, 0);
        this.pinned = pinned;
        this.muted = muted;
        this.updatedAt = updatedAt;
    }

    public boolean isGroup() {
        return type == ConversationType.GROUP;
    }

    public boolean isSingle() {
        return type == ConversationType.SINGLE;
    }

    public Conversation withLastMessage(ChatMessage message) {
        long messageTime = message == null ? System.currentTimeMillis() : message.createdAt();
        return new Conversation(
                conversationId,
                type,
                title,
                avatarUrl,
                message,
                unreadCount,
                pinned,
                muted,
                messageTime > 0 ? messageTime : System.currentTimeMillis()
        );
    }

    public Conversation withUnreadCount(int unreadCount) {
        return new Conversation(
                conversationId,
                type,
                title,
                avatarUrl,
                lastMessage,
                unreadCount,
                pinned,
                muted,
                System.currentTimeMillis()
        );
    }

    public Conversation markRead() {
        return withUnreadCount(0);
    }


    public Conversation withTitle(String title) {
        return new Conversation(conversationId, type, title, avatarUrl, lastMessage, unreadCount, pinned, muted, System.currentTimeMillis());
    }

    public Conversation withAvatarUrl(String avatarUrl) {
        return new Conversation(conversationId, type, title, avatarUrl, lastMessage, unreadCount, pinned, muted, System.currentTimeMillis());
    }

    public Conversation withPinned(boolean pinned) {
        return new Conversation(conversationId, type, title, avatarUrl, lastMessage, unreadCount, pinned, muted, System.currentTimeMillis());
    }

    public Conversation withMuted(boolean muted) {
        return new Conversation(conversationId, type, title, avatarUrl, lastMessage, unreadCount, pinned, muted, System.currentTimeMillis());
    }

    public String conversationId() {
        return conversationId;
    }

    public String getConversationId() {
        return conversationId;
    }

    public ConversationType type() {
        return type;
    }

    public ConversationType getType() {
        return type;
    }

    public String title() {
        return title;
    }

    public String getTitle() {
        return title;
    }

    public String avatarUrl() {
        return avatarUrl;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public ChatMessage lastMessage() {
        return lastMessage;
    }

    public ChatMessage getLastMessage() {
        return lastMessage;
    }

    public int unreadCount() {
        return unreadCount;
    }

    public int getUnreadCount() {
        return unreadCount;
    }

    public boolean pinned() {
        return pinned;
    }

    public boolean isPinned() {
        return pinned;
    }

    public boolean muted() {
        return muted;
    }

    public boolean isMuted() {
        return muted;
    }

    public long updatedAt() {
        return updatedAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public String toString() {
        return "Conversation{"
                + "conversationId='" + conversationId + '\''
                + ", type=" + type
                + ", title='" + title + '\''
                + ", unreadCount=" + unreadCount
                + ", pinned=" + pinned
                + ", muted=" + muted
                + ", updatedAt=" + updatedAt
                + '}';
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }
}
