package org.pc.chat;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.common.websocket.WsEnvelope;
import org.pc.media.Attachment;
import org.pc.media.AttachmentService;
import org.pc.media.ImageMessageService;
import org.pc.session.UserSession;
import org.pc.websocket.RealtimeEventListener;
import org.pc.websocket.RealtimeWebSocketClient;

public class ChatService {
    private final RealtimeWebSocketClient realtimeClient;
    private final MessageRepository messageRepository;
    private final ConversationService conversationService;
    private final AttachmentService attachmentService;
    private final UserSession session;

    public ChatService() {
        this(new RealtimeWebSocketClient(), new MessageRepository(), new ConversationRepository(), null, null);
    }

    public ChatService(
            RealtimeWebSocketClient realtimeClient,
            MessageRepository messageRepository,
            ConversationRepository conversationRepository,
            AttachmentService attachmentService,
            UserSession session
    ) {
        this(
                realtimeClient,
                messageRepository,
                new ConversationService(conversationRepository, messageRepository, realtimeClient),
                attachmentService,
                session
        );
    }

    public ChatService(
            RealtimeWebSocketClient realtimeClient,
            MessageRepository messageRepository,
            ConversationService conversationService,
            AttachmentService attachmentService,
            UserSession session
    ) {
        this.realtimeClient = Objects.requireNonNull(realtimeClient, "realtimeClient");
        this.messageRepository = Objects.requireNonNull(messageRepository, "messageRepository");
        this.conversationService = Objects.requireNonNull(conversationService, "conversationService");
        this.attachmentService = attachmentService == null ? new AttachmentService(realtimeClient) : attachmentService;
        this.session = session == null ? realtimeClient.session() : session;
        registerMessageEventHandlers();
    }

    public CompletableFuture<ChatMessage> sendTextMessage(String conversationId, String text) {
        requireText(conversationId, "conversationId");
        requireText(text, "text");
        ChatMessage message = newOutgoingMessage(conversationId, MessageType.TEXT, text, "", "", "");
        return sendMessage(message);
    }

    public CompletableFuture<ChatMessage> sendGroupTextMessage(String groupId, String text) {
        requireText(groupId, "groupId");
        return sendTextMessage(groupConversationId(groupId), text);
    }

    public CompletableFuture<ChatMessage> sendImageMessage(String conversationId, Path imagePath) {
        requireText(conversationId, "conversationId");
        Objects.requireNonNull(imagePath, "imagePath");
        return new ImageMessageService(attachmentService, this).sendImage(conversationId, imagePath);
    }

    public CompletableFuture<ChatMessage> sendGroupImageMessage(String groupId, Path imagePath) {
        requireText(groupId, "groupId");
        return sendImageMessage(groupConversationId(groupId), imagePath);
    }

    public CompletableFuture<ChatMessage> sendImageAttachment(String conversationId, Attachment attachment) {
        requireText(conversationId, "conversationId");
        Objects.requireNonNull(attachment, "attachment");
        if (!attachment.isImage()) {
            throw new IllegalArgumentException("attachment must be an image: " + attachment.attachmentId());
        }
        ChatMessage message = newOutgoingMessage(
                conversationId,
                MessageType.IMAGE,
                attachment.fileName(),
                attachment.attachmentId(),
                attachment.localPath(),
                attachment.remoteUrl()
        );
        return sendMessage(message);
    }

    public void receiveMessage(ChatMessage message) {
        ChatMessage receivedMessage = normalizeReceivedMessage(message);
        messageRepository.save(receivedMessage);
        conversationService.updateLastMessage(receivedMessage);
        if (!receivedMessage.isOutgoing(session.userId())) {
            conversationService.incrementUnreadCount(receivedMessage.conversationId());
        }
    }

    public void receiveGroupMessage(ChatMessage message) {
        Objects.requireNonNull(message, "message");
        receiveMessage(message.conversationId().startsWith("group:")
                ? message
                : new ChatMessage(
                message.messageId(),
                message.clientMessageId(),
                groupConversationId(message.conversationId()),
                message.senderId(),
                message.senderName(),
                message.type(),
                message.content(),
                message.attachmentId(),
                message.localPath(),
                message.remoteUrl(),
                message.status(),
                message.createdAt(),
                message.sentAt()
        ));
    }

    public void handleMessageEvent(WsEnvelope envelope) {
        Objects.requireNonNull(envelope, "envelope");
        ChatMessage message = messageFromPayload(envelope.payload());
        if (message == null) {
            return;
        }
        if (message.conversationId().startsWith("group:")) {
            receiveGroupMessage(message);
        } else {
            receiveMessage(message);
        }
    }

    public List<ChatMessage> loadHistory(String conversationId, int limit, long beforeMessageId) {
        requireText(conversationId, "conversationId");
        return messageRepository.findByConversationId(conversationId, limit, beforeMessageId);
    }

    public List<ChatMessage> loadGroupHistory(String groupId, int limit, long beforeMessageId) {
        requireText(groupId, "groupId");
        return loadHistory(groupConversationId(groupId), limit, beforeMessageId);
    }

    public void markAsRead(String conversationId) {
        requireText(conversationId, "conversationId");
        conversationService.markAsRead(conversationId);
        realtimeClient.sendEnvelope(WsEnvelope.of("chat.conversation.read", readPayload(conversationId)));
    }

    public void resendMessage(String messageId) {
        ChatMessage message = requireMessage(messageId);
        sendMessage(message.withStatus(MessageStatus.SENDING));
    }

    public void revokeMessage(String messageId) {
        ChatMessage message = requireMessage(messageId);
        ChatMessage revokedMessage = message.withStatus(MessageStatus.REVOKED);
        messageRepository.save(revokedMessage);
        conversationService.updateLastMessage(revokedMessage);
        realtimeClient.sendEnvelope(WsEnvelope.of("chat.message.revoke", revokePayload(revokedMessage)));
    }

    public void deleteLocalMessage(String messageId) {
        requireText(messageId, "messageId");
        messageRepository.deleteLocal(messageId);
    }

    public MessageRepository messageRepository() {
        return messageRepository;
    }

    public ConversationService conversationService() {
        return conversationService;
    }

    public RealtimeWebSocketClient realtimeClient() {
        return realtimeClient;
    }

    public AttachmentService attachmentService() {
        return attachmentService;
    }

    public UserSession session() {
        return session;
    }

    private void registerMessageEventHandlers() {
        registerMessageEventHandler("chat.message");
        registerMessageEventHandler("chat.message.received");
        registerMessageEventHandler("group.message");
        registerMessageEventHandler("group.message.received");
    }

    private void registerMessageEventHandler(String eventType) {
        realtimeClient.eventRouter().register(eventType, new RealtimeEventListener() {
            @Override
            public String eventType() {
                return eventType;
            }

            @Override
            public void onEvent(WsEnvelope envelope) {
                handleMessageEvent(envelope);
            }
        });
    }

    private CompletableFuture<ChatMessage> sendMessage(ChatMessage message) {
        conversationService.ensureConversation(message.conversationId(), inferConversationType(message.conversationId()), message.conversationId());
        messageRepository.save(message);
        conversationService.updateLastMessage(message);
        try {
            realtimeClient.sendEnvelope(WsEnvelope.of(sendEventType(message), messagePayload(message)));
            ChatMessage sentMessage = message.withStatus(MessageStatus.SENT);
            messageRepository.save(sentMessage);
            conversationService.updateLastMessage(sentMessage);
            return CompletableFuture.completedFuture(sentMessage);
        } catch (RuntimeException exception) {
            ChatMessage failedMessage = message.withStatus(MessageStatus.FAILED);
            messageRepository.save(failedMessage);
            conversationService.updateLastMessage(failedMessage);
            return CompletableFuture.completedFuture(failedMessage);
        }
    }

    private ChatMessage newOutgoingMessage(
            String conversationId,
            MessageType type,
            String content,
            String attachmentId,
            String localPath,
            String remoteUrl
    ) {
        long now = System.currentTimeMillis();
        return new ChatMessage(
                "",
                UUID.randomUUID().toString(),
                conversationId,
                session.userId(),
                session.displayName(),
                type,
                content,
                attachmentId,
                localPath,
                remoteUrl,
                MessageStatus.SENDING,
                now,
                0L
        );
    }

    private ChatMessage normalizeReceivedMessage(ChatMessage message) {
        Objects.requireNonNull(message, "message");
        long createdAt = message.createdAt() > 0 ? message.createdAt() : System.currentTimeMillis();
        String messageId = message.messageId();
        String clientMessageId = message.clientMessageId();
        if (isBlank(messageId) && isBlank(clientMessageId)) {
            clientMessageId = UUID.randomUUID().toString();
        }
        return new ChatMessage(
                messageId,
                clientMessageId,
                message.conversationId(),
                message.senderId(),
                message.senderName(),
                message.type() == null ? MessageType.TEXT : message.type(),
                message.content(),
                message.attachmentId(),
                message.localPath(),
                message.remoteUrl(),
                message.status() == null ? MessageStatus.SENT : message.status(),
                createdAt,
                message.sentAt()
        );
    }

    private ChatMessage requireMessage(String messageId) {
        requireText(messageId, "messageId");
        return messageRepository.findById(messageId)
                .orElseThrow(() -> new IllegalArgumentException("message not found: " + messageId));
    }

    private static ConversationType inferConversationType(String conversationId) {
        return conversationId != null && conversationId.startsWith("group:") ? ConversationType.GROUP : ConversationType.SINGLE;
    }

    private static String sendEventType(ChatMessage message) {
        return inferConversationType(message.conversationId()) == ConversationType.GROUP ? "group.message.send" : "chat.message.send";
    }

    private static String messagePayload(ChatMessage message) {
        return "{"
                + jsonField("messageId", message.messageId()) + ","
                + jsonField("clientMessageId", message.clientMessageId()) + ","
                + jsonField("conversationId", message.conversationId()) + ","
                + jsonField("groupId", extractGroupId(message.conversationId())) + ","
                + numericField("senderId", message.senderId()) + ","
                + jsonField("senderName", message.senderName()) + ","
                + jsonField("type", enumName(message.type())) + ","
                + jsonField("content", message.content()) + ","
                + jsonField("attachmentId", message.attachmentId()) + ","
                + jsonField("localPath", message.localPath()) + ","
                + jsonField("remoteUrl", message.remoteUrl()) + ","
                + jsonField("status", enumName(message.status())) + ","
                + numericField("createdAt", message.createdAt()) + ","
                + numericField("sentAt", message.sentAt())
                + "}";
    }

    private static String readPayload(String conversationId) {
        return "{" + jsonField("conversationId", conversationId) + "," + numericField("readAt", System.currentTimeMillis()) + "}";
    }

    private static String revokePayload(ChatMessage message) {
        return "{"
                + jsonField("messageId", firstNonBlank(message.messageId(), message.clientMessageId())) + ","
                + jsonField("clientMessageId", message.clientMessageId()) + ","
                + jsonField("conversationId", message.conversationId())
                + "}";
    }

    private static ChatMessage messageFromPayload(String payload) {
        Map<String, String> values = parseObject(payload);
        String conversationId = firstNonBlank(values.get("conversationId"), groupConversationId(values.get("groupId")));
        if (isBlank(conversationId)) {
            return null;
        }
        return new ChatMessage(
                values.get("messageId"),
                values.get("clientMessageId"),
                conversationId,
                parseLong(values.get("senderId"), 0L),
                values.get("senderName"),
                enumValue(MessageType.class, values.get("type"), MessageType.TEXT),
                values.get("content"),
                values.get("attachmentId"),
                values.get("localPath"),
                values.get("remoteUrl"),
                enumValue(MessageStatus.class, values.get("status"), MessageStatus.SENT),
                parseLong(values.get("createdAt"), System.currentTimeMillis()),
                parseLong(values.get("sentAt"), System.currentTimeMillis())
        );
    }

    private static String groupConversationId(String groupId) {
        if (isBlank(groupId)) {
            return "";
        }
        return groupId.startsWith("group:") ? groupId : "group:" + groupId;
    }

    private static String extractGroupId(String conversationId) {
        if (conversationId == null || !conversationId.startsWith("group:")) {
            return "";
        }
        return conversationId.substring("group:".length());
    }

    private static String jsonField(String name, String value) {
        return quote(name) + ":" + quote(value == null ? "" : value);
    }

    private static String numericField(String name, long value) {
        return quote(name) + ":" + value;
    }

    private static String quote(String value) {
        StringBuilder builder = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (current == '\\' || current == '"') {
                builder.append('\\');
            }
            builder.append(current);
        }
        return builder.append('"').toString();
    }

    private static String enumName(Enum<?> value) {
        return value == null ? "" : value.name();
    }

    private static String firstNonBlank(String first, String second) {
        return isBlank(first) ? second : first;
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

    private static <E extends Enum<E>> E enumValue(Class<E> enumType, String value, E defaultValue) {
        if (isBlank(value)) {
            return defaultValue;
        }
        try {
            return Enum.valueOf(enumType, value.trim());
        } catch (IllegalArgumentException exception) {
            return defaultValue;
        }
    }

    private static Map<String, String> parseObject(String json) {
        Map<String, String> values = new java.util.LinkedHashMap<>();
        if (json == null) {
            return values;
        }
        int index = skipWhitespace(json, 0);
        if (index >= json.length() || json.charAt(index) != '{') {
            return values;
        }
        index++;
        while (index < json.length()) {
            index = skipWhitespace(json, index);
            if (index >= json.length() || json.charAt(index) == '}') {
                break;
            }
            ParsedString key = readString(json, index);
            if (key == null) {
                break;
            }
            index = skipWhitespace(json, key.nextIndex());
            if (index >= json.length() || json.charAt(index) != ':') {
                break;
            }
            index = skipWhitespace(json, index + 1);
            ParsedValue value = readValue(json, index);
            if (value == null) {
                break;
            }
            values.put(key.value(), value.value());
            index = skipWhitespace(json, value.nextIndex());
            if (index < json.length() && json.charAt(index) == ',') {
                index++;
            }
        }
        return values;
    }

    private static ParsedValue readValue(String json, int index) {
        if (index >= json.length()) {
            return null;
        }
        if (json.charAt(index) == '"') {
            ParsedString parsedString = readString(json, index);
            return parsedString == null ? null : new ParsedValue(parsedString.value(), parsedString.nextIndex());
        }
        int valueStart = index;
        while (index < json.length() && json.charAt(index) != ',' && json.charAt(index) != '}') {
            index++;
        }
        return new ParsedValue(json.substring(valueStart, index).trim(), index);
    }

    private static ParsedString readString(String json, int index) {
        if (index >= json.length() || json.charAt(index) != '"') {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        boolean escaped = false;
        for (int currentIndex = index + 1; currentIndex < json.length(); currentIndex++) {
            char current = json.charAt(currentIndex);
            if (escaped) {
                builder.append(current);
                escaped = false;
            } else if (current == '\\') {
                escaped = true;
            } else if (current == '"') {
                return new ParsedString(builder.toString(), currentIndex + 1);
            } else {
                builder.append(current);
            }
        }
        return null;
    }

    private static int skipWhitespace(String value, int index) {
        while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        return index;
    }

    private record ParsedString(String value, int nextIndex) {
    }

    private record ParsedValue(String value, int nextIndex) {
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
