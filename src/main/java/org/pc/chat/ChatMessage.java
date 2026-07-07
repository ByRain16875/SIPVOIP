package org.pc.chat;

import java.util.Objects;

public class ChatMessage {
    private String messageId;
    private String clientMessageId;
    private String conversationId;
    private long senderId;
    private String senderName;
    private MessageType type;
    private String content;
    private String attachmentId;
    private String localPath;
    private String remoteUrl;
    private MessageStatus status;
    private long createdAt;
    private long sentAt;

    public ChatMessage() {
        this.messageId = "";
        this.clientMessageId = "";
        this.conversationId = "";
        this.senderName = "";
        this.type = MessageType.TEXT;
        this.content = "";
        this.attachmentId = "";
        this.localPath = "";
        this.remoteUrl = "";
        this.status = MessageStatus.SENDING;
    }

    public ChatMessage(
            String messageId,
            String clientMessageId,
            String conversationId,
            long senderId,
            String senderName,
            MessageType type,
            String content,
            String attachmentId,
            String localPath,
            String remoteUrl,
            MessageStatus status,
            long createdAt,
            long sentAt
    ) {
        this.messageId = normalize(messageId);
        this.clientMessageId = normalize(clientMessageId);
        this.conversationId = requireText(conversationId, "conversationId");
        this.senderId = senderId;
        this.senderName = normalize(senderName);
        this.type = Objects.requireNonNull(type, "type");
        this.content = normalize(content);
        this.attachmentId = normalize(attachmentId);
        this.localPath = normalize(localPath);
        this.remoteUrl = normalize(remoteUrl);
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = createdAt;
        this.sentAt = sentAt;
    }

    public boolean isOutgoing(long currentUserId) {
        return senderId == currentUserId;
    }

    public boolean isImage() {
        return type == MessageType.IMAGE;
    }

    public boolean isText() {
        return type == MessageType.TEXT;
    }

    public ChatMessage withStatus(MessageStatus status) {
        return new ChatMessage(
                messageId,
                clientMessageId,
                conversationId,
                senderId,
                senderName,
                type,
                content,
                attachmentId,
                localPath,
                remoteUrl,
                status,
                createdAt,
                status == MessageStatus.SENT && sentAt <= 0 ? System.currentTimeMillis() : sentAt
        );
    }

    public ChatMessage withServerId(String messageId) {
        return new ChatMessage(
                messageId,
                clientMessageId,
                conversationId,
                senderId,
                senderName,
                type,
                content,
                attachmentId,
                localPath,
                remoteUrl,
                status,
                createdAt,
                sentAt
        );
    }

    public String messageId() {
        return messageId;
    }

    public String getMessageId() {
        return messageId;
    }

    public String clientMessageId() {
        return clientMessageId;
    }

    public String getClientMessageId() {
        return clientMessageId;
    }

    public String conversationId() {
        return conversationId;
    }

    public String getConversationId() {
        return conversationId;
    }

    public long senderId() {
        return senderId;
    }

    public long getSenderId() {
        return senderId;
    }

    public String senderName() {
        return senderName;
    }

    public String getSenderName() {
        return senderName;
    }

    public MessageType type() {
        return type;
    }

    public MessageType getType() {
        return type;
    }

    public String content() {
        return content;
    }

    public String getContent() {
        return content;
    }

    public String attachmentId() {
        return attachmentId;
    }

    public String getAttachmentId() {
        return attachmentId;
    }

    public String localPath() {
        return localPath;
    }

    public String getLocalPath() {
        return localPath;
    }

    public String remoteUrl() {
        return remoteUrl;
    }

    public String getRemoteUrl() {
        return remoteUrl;
    }

    public MessageStatus status() {
        return status;
    }

    public MessageStatus getStatus() {
        return status;
    }

    public long createdAt() {
        return createdAt;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long sentAt() {
        return sentAt;
    }

    public long getSentAt() {
        return sentAt;
    }

    @Override
    public String toString() {
        return "ChatMessage{"
                + "messageId='" + messageId + '\''
                + ", clientMessageId='" + clientMessageId + '\''
                + ", conversationId='" + conversationId + '\''
                + ", senderId=" + senderId
                + ", type=" + type
                + ", status=" + status
                + ", createdAt=" + createdAt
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
