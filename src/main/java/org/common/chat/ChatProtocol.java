package org.common.chat;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.pc.chat.ChatMessage;
import org.pc.chat.MessageStatus;
import org.pc.chat.MessageType;

public final class ChatProtocol {
    public static final String CHAT_MESSAGE_SEND = "chat.message.send";
    public static final String CHAT_MESSAGE = "chat.message";
    public static final String CHAT_MESSAGE_RECEIVED = "chat.message.received";
    public static final String CHAT_MESSAGE_ACK = "chat.message.ack";
    public static final String CHAT_MESSAGE_DELIVERED = "chat.message.delivered";
    public static final String CHAT_CONVERSATION_READ = "chat.conversation.read";
    public static final String CHAT_MESSAGE_REVOKE = "chat.message.revoke";

    public static final String GROUP_MESSAGE_SEND = "group.message.send";
    public static final String GROUP_MESSAGE = "group.message";
    public static final String GROUP_MESSAGE_RECEIVED = "group.message.received";

    public static final String FIELD_MESSAGE_ID = "messageId";
    public static final String FIELD_CLIENT_MESSAGE_ID = "clientMessageId";
    public static final String FIELD_CONVERSATION_ID = "conversationId";
    public static final String FIELD_GROUP_ID = "groupId";
    public static final String FIELD_SENDER_ID = "senderId";
    public static final String FIELD_SENDER_NAME = "senderName";
    public static final String FIELD_TYPE = "type";
    public static final String FIELD_CONTENT = "content";
    public static final String FIELD_ATTACHMENT_ID = "attachmentId";
    public static final String FIELD_LOCAL_PATH = "localPath";
    public static final String FIELD_REMOTE_URL = "remoteUrl";
    public static final String FIELD_STATUS = "status";
    public static final String FIELD_CREATED_AT = "createdAt";
    public static final String FIELD_SENT_AT = "sentAt";
    public static final String FIELD_READ_AT = "readAt";
    public static final String FIELD_SERVER_MESSAGE_ID = "serverMessageId";

    private ChatProtocol() {
    }

    public static String sendEventType(ChatMessage message) {
        Objects.requireNonNull(message, "message");
        return sendEventType(message.conversationId());
    }

    public static String sendEventType(String conversationId) {
        return isGroupConversation(conversationId) ? GROUP_MESSAGE_SEND : CHAT_MESSAGE_SEND;
    }

    public static boolean isMessageEvent(String eventType) {
        return CHAT_MESSAGE.equals(eventType)
                || CHAT_MESSAGE_RECEIVED.equals(eventType)
                || GROUP_MESSAGE.equals(eventType)
                || GROUP_MESSAGE_RECEIVED.equals(eventType);
    }

    public static boolean isGroupMessageEvent(String eventType) {
        return GROUP_MESSAGE.equals(eventType)
                || GROUP_MESSAGE_RECEIVED.equals(eventType)
                || GROUP_MESSAGE_SEND.equals(eventType);
    }

    public static String messagePayload(ChatMessage message) {
        Objects.requireNonNull(message, "message");
        return "{"
                + jsonField(FIELD_MESSAGE_ID, message.messageId()) + ","
                + jsonField(FIELD_CLIENT_MESSAGE_ID, message.clientMessageId()) + ","
                + jsonField(FIELD_CONVERSATION_ID, message.conversationId()) + ","
                + jsonField(FIELD_GROUP_ID, extractGroupId(message.conversationId())) + ","
                + numericField(FIELD_SENDER_ID, message.senderId()) + ","
                + jsonField(FIELD_SENDER_NAME, message.senderName()) + ","
                + jsonField(FIELD_TYPE, enumName(message.type())) + ","
                + jsonField(FIELD_CONTENT, message.content()) + ","
                + jsonField(FIELD_ATTACHMENT_ID, message.attachmentId()) + ","
                + jsonField(FIELD_LOCAL_PATH, message.localPath()) + ","
                + jsonField(FIELD_REMOTE_URL, message.remoteUrl()) + ","
                + jsonField(FIELD_STATUS, enumName(message.status())) + ","
                + numericField(FIELD_CREATED_AT, message.createdAt()) + ","
                + numericField(FIELD_SENT_AT, message.sentAt())
                + "}";
    }

    public static ChatMessage messageFromPayload(String payload) {
        Map<String, String> values = parse(payload);
        String conversationId = firstNonBlank(values.get(FIELD_CONVERSATION_ID), groupConversationId(values.get(FIELD_GROUP_ID)));
        if (isBlank(conversationId)) {
            return null;
        }
        return new ChatMessage(
                values.get(FIELD_MESSAGE_ID),
                values.get(FIELD_CLIENT_MESSAGE_ID),
                conversationId,
                parseLong(values.get(FIELD_SENDER_ID), 0L),
                values.get(FIELD_SENDER_NAME),
                parseMessageType(values.get(FIELD_TYPE), MessageType.TEXT),
                values.get(FIELD_CONTENT),
                values.get(FIELD_ATTACHMENT_ID),
                values.get(FIELD_LOCAL_PATH),
                values.get(FIELD_REMOTE_URL),
                parseMessageStatus(values.get(FIELD_STATUS), MessageStatus.SENT),
                parseLong(values.get(FIELD_CREATED_AT), System.currentTimeMillis()),
                parseLong(values.get(FIELD_SENT_AT), System.currentTimeMillis())
        );
    }

    public static String readPayload(String conversationId) {
        return readPayload(conversationId, System.currentTimeMillis());
    }

    public static String readPayload(String conversationId, long readAt) {
        return "{"
                + jsonField(FIELD_CONVERSATION_ID, conversationId) + ","
                + numericField(FIELD_READ_AT, readAt)
                + "}";
    }

    public static String revokePayload(ChatMessage message) {
        Objects.requireNonNull(message, "message");
        return revokePayload(
                firstNonBlank(message.messageId(), message.clientMessageId()),
                message.clientMessageId(),
                message.conversationId()
        );
    }

    public static String revokePayload(String messageId, String clientMessageId, String conversationId) {
        return "{"
                + jsonField(FIELD_MESSAGE_ID, messageId) + ","
                + jsonField(FIELD_CLIENT_MESSAGE_ID, clientMessageId) + ","
                + jsonField(FIELD_CONVERSATION_ID, conversationId)
                + "}";
    }

    public static String ackPayload(String clientMessageId, String serverMessageId) {
        return "{"
                + jsonField(FIELD_CLIENT_MESSAGE_ID, clientMessageId) + ","
                + jsonField(FIELD_SERVER_MESSAGE_ID, serverMessageId)
                + "}";
    }

    public static String deliveryPayload(String messageId) {
        return "{"
                + jsonField(FIELD_MESSAGE_ID, messageId) + ","
                + numericField("deliveredAt", System.currentTimeMillis())
                + "}";
    }

    public static MessageType parseMessageType(String value) {
        return parseMessageType(value, MessageType.TEXT);
    }

    public static MessageType parseMessageType(String value, MessageType defaultValue) {
        return enumValue(MessageType.class, value, defaultValue);
    }

    public static MessageStatus parseMessageStatus(String value) {
        return parseMessageStatus(value, MessageStatus.SENT);
    }

    public static MessageStatus parseMessageStatus(String value, MessageStatus defaultValue) {
        return enumValue(MessageStatus.class, value, defaultValue);
    }

    public static Map<String, String> parse(String json) {
        Map<String, String> values = new LinkedHashMap<>();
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
            if (index < json.length() && json.charAt(index) == '}') {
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

            ParsedValue parsedValue = readValue(json, index);
            if (parsedValue == null) {
                break;
            }
            values.put(key.value(), parsedValue.value());
            index = skipWhitespace(json, parsedValue.nextIndex());

            if (index < json.length() && json.charAt(index) == ',') {
                index++;
            }
        }
        return values;
    }

    public static String groupConversationId(String groupId) {
        if (isBlank(groupId)) {
            return "";
        }
        return groupId.startsWith("group:") ? groupId : "group:" + groupId;
    }

    public static String extractGroupId(String conversationId) {
        if (!isGroupConversation(conversationId)) {
            return "";
        }
        return conversationId.substring("group:".length());
    }

    public static boolean isGroupConversation(String conversationId) {
        return conversationId != null && conversationId.startsWith("group:");
    }

    private static ParsedValue readValue(String json, int index) {
        if (index >= json.length()) {
            return null;
        }

        char current = json.charAt(index);
        if (current == '"') {
            ParsedString parsedString = readString(json, index);
            return parsedString == null ? null : new ParsedValue(parsedString.value(), parsedString.nextIndex());
        }
        if (current == '{' || current == '[') {
            return readStructuredValue(json, index);
        }

        int valueStart = index;
        while (index < json.length() && json.charAt(index) != ',' && json.charAt(index) != '}') {
            index++;
        }
        return new ParsedValue(json.substring(valueStart, index).trim(), index);
    }

    private static ParsedValue readStructuredValue(String json, int index) {
        char open = json.charAt(index);
        char close = open == '{' ? '}' : ']';
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;

        for (int currentIndex = index; currentIndex < json.length(); currentIndex++) {
            char current = json.charAt(currentIndex);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (current == '\\') {
                    escaped = true;
                } else if (current == '"') {
                    inString = false;
                }
                continue;
            }

            if (current == '"') {
                inString = true;
            } else if (current == open) {
                depth++;
            } else if (current == close) {
                depth--;
                if (depth == 0) {
                    int nextIndex = currentIndex + 1;
                    return new ParsedValue(json.substring(index, nextIndex), nextIndex);
                }
            }
        }
        return null;
    }

    private static ParsedString readString(String json, int index) {
        if (index >= json.length() || json.charAt(index) != '"') {
            return null;
        }

        StringBuilder builder = new StringBuilder();
        index++;
        while (index < json.length()) {
            char current = json.charAt(index++);
            if (current == '"') {
                return new ParsedString(builder.toString(), index);
            }
            if (current == '\\' && index < json.length()) {
                char escaped = json.charAt(index++);
                switch (escaped) {
                    case '"' -> builder.append('"');
                    case '\\' -> builder.append('\\');
                    case 'b' -> builder.append('\b');
                    case 'f' -> builder.append('\f');
                    case 'n' -> builder.append('\n');
                    case 'r' -> builder.append('\r');
                    case 't' -> builder.append('\t');
                    default -> builder.append(escaped);
                }
            } else {
                builder.append(current);
            }
        }
        return null;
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
            switch (current) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\b' -> builder.append("\\b");
                case '\f' -> builder.append("\\f");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> builder.append(current);
            }
        }
        return builder.append('"').toString();
    }

    private static int skipWhitespace(String value, int index) {
        while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        return index;
    }

    private static String enumName(Enum<?> value) {
        return value == null ? "" : value.name();
    }

    private static <E extends Enum<E>> E enumValue(Class<E> enumType, String value, E defaultValue) {
        if (isBlank(value)) {
            return defaultValue;
        }
        try {
            return Enum.valueOf(enumType, value.trim().toUpperCase(Locale.ROOT));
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

    private static String firstNonBlank(String first, String second) {
        return isBlank(first) ? second : first;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record ParsedString(String value, int nextIndex) {
    }

    private record ParsedValue(String value, int nextIndex) {
    }
}
