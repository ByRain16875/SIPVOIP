package org.common.contact;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.pc.contact.Contact;
import org.pc.contact.ContactRequest;
import org.pc.contact.ContactRequestStatus;
import org.pc.contact.ContactStatus;

public final class ContactProtocol {
    public static final String CONTACT_REQUEST_ADD = "contact.request.add";
    public static final String CONTACT_REQUEST_RECEIVED = "contact.request.received";
    public static final String CONTACT_REQUEST_ACCEPT = "contact.request.accept";
    public static final String CONTACT_REQUEST_REJECT = "contact.request.reject";
    public static final String CONTACT_REQUEST_HANDLED = "contact.request.handled";
    public static final String CONTACT_USER_SEARCH = "contact.user.search";
    public static final String CONTACT_USER_SEARCH_RESULT = "contact.user.search.result";
    public static final String CONTACT_DELETE = "contact.delete";
    public static final String CONTACT_REMARK_UPDATE = "contact.remark.update";
    public static final String CONTACT_UPDATED = "contact.updated";

    public static final String FIELD_REQUEST_ID = "requestId";
    public static final String FIELD_FROM_USER_ID = "fromUserId";
    public static final String FIELD_FROM_USERNAME = "fromUsername";
    public static final String FIELD_TO_USER_ID = "toUserId";
    public static final String FIELD_TARGET_USERNAME = "targetUsername";
    public static final String FIELD_REMARK = "remark";
    public static final String FIELD_STATUS = "status";
    public static final String FIELD_REASON = "reason";
    public static final String FIELD_CREATED_AT = "createdAt";
    public static final String FIELD_HANDLED_AT = "handledAt";
    public static final String FIELD_USER_ID = "userId";
    public static final String FIELD_USERNAME = "username";
    public static final String FIELD_DISPLAY_NAME = "displayName";
    public static final String FIELD_AVATAR_URL = "avatarUrl";
    public static final String FIELD_ADDED_AT = "addedAt";
    public static final String FIELD_UPDATED_AT = "updatedAt";
    public static final String FIELD_KEYWORD = "keyword";

    private ContactProtocol() {
    }

    public static String addRequestPayload(String targetUsername, ContactRequest request) {
        Objects.requireNonNull(request, "request");
        return "{"
                + jsonField(FIELD_REQUEST_ID, request.requestId()) + ","
                + numericField(FIELD_FROM_USER_ID, request.fromUserId()) + ","
                + jsonField(FIELD_FROM_USERNAME, request.fromUsername()) + ","
                + numericField(FIELD_TO_USER_ID, request.toUserId()) + ","
                + jsonField(FIELD_TARGET_USERNAME, targetUsername) + ","
                + jsonField(FIELD_REMARK, request.remark()) + ","
                + jsonField(FIELD_STATUS, enumName(request.status())) + ","
                + numericField(FIELD_CREATED_AT, request.createdAt())
                + "}";
    }

    public static String requestPayload(ContactRequest request) {
        Objects.requireNonNull(request, "request");
        return "{"
                + jsonField(FIELD_REQUEST_ID, request.requestId()) + ","
                + numericField(FIELD_FROM_USER_ID, request.fromUserId()) + ","
                + jsonField(FIELD_FROM_USERNAME, request.fromUsername()) + ","
                + numericField(FIELD_TO_USER_ID, request.toUserId()) + ","
                + jsonField(FIELD_REMARK, request.remark()) + ","
                + jsonField(FIELD_STATUS, enumName(request.status())) + ","
                + numericField(FIELD_CREATED_AT, request.createdAt()) + ","
                + numericField(FIELD_HANDLED_AT, request.handledAt())
                + "}";
    }

    public static ContactRequest requestFromPayload(String payload) {
        Map<String, String> values = parse(payload);
        String requestId = values.get(FIELD_REQUEST_ID);
        if (isBlank(requestId)) {
            return null;
        }
        return new ContactRequest(
                requestId,
                parseLong(values.get(FIELD_FROM_USER_ID), 0L),
                values.get(FIELD_FROM_USERNAME),
                parseLong(values.get(FIELD_TO_USER_ID), 0L),
                values.get(FIELD_REMARK),
                parseRequestStatus(values.get(FIELD_STATUS), ContactRequestStatus.PENDING),
                parseLong(values.get(FIELD_CREATED_AT), System.currentTimeMillis()),
                parseLong(values.get(FIELD_HANDLED_AT), 0L)
        );
    }

    public static String requestActionPayload(ContactRequest request, String reason) {
        Objects.requireNonNull(request, "request");
        return "{"
                + jsonField(FIELD_REQUEST_ID, request.requestId()) + ","
                + numericField(FIELD_FROM_USER_ID, request.fromUserId()) + ","
                + numericField(FIELD_TO_USER_ID, request.toUserId()) + ","
                + jsonField(FIELD_STATUS, enumName(request.status())) + ","
                + jsonField(FIELD_REASON, reason) + ","
                + numericField(FIELD_HANDLED_AT, request.handledAt())
                + "}";
    }

    public static String contactPayload(Contact contact) {
        Objects.requireNonNull(contact, "contact");
        return "{"
                + numericField(FIELD_USER_ID, contact.userId()) + ","
                + jsonField(FIELD_USERNAME, contact.username()) + ","
                + jsonField(FIELD_DISPLAY_NAME, contact.displayName()) + ","
                + jsonField(FIELD_REMARK, contact.remark()) + ","
                + jsonField(FIELD_AVATAR_URL, contact.avatarUrl()) + ","
                + jsonField(FIELD_STATUS, enumName(contact.status())) + ","
                + numericField(FIELD_ADDED_AT, contact.addedAt()) + ","
                + numericField(FIELD_UPDATED_AT, contact.updatedAt())
                + "}";
    }

    public static Contact contactFromPayload(String payload) {
        Map<String, String> values = parse(payload);
        long userId = parseLong(values.get(FIELD_USER_ID), 0L);
        if (userId <= 0) {
            return null;
        }
        return new Contact(
                userId,
                values.get(FIELD_USERNAME),
                values.get(FIELD_DISPLAY_NAME),
                values.get(FIELD_REMARK),
                values.get(FIELD_AVATAR_URL),
                parseContactStatus(values.get(FIELD_STATUS), ContactStatus.NORMAL),
                parseLong(values.get(FIELD_ADDED_AT), 0L),
                parseLong(values.get(FIELD_UPDATED_AT), 0L)
        );
    }

    public static String searchPayload(String keyword) {
        return "{" + jsonField(FIELD_KEYWORD, keyword) + "}";
    }

    public static String userPayload(long userId) {
        return "{" + numericField(FIELD_USER_ID, userId) + "}";
    }

    public static String remarkPayload(long userId, String remark) {
        return "{"
                + numericField(FIELD_USER_ID, userId) + ","
                + jsonField(FIELD_REMARK, remark)
                + "}";
    }

    public static ContactRequestStatus parseRequestStatus(String value) {
        return parseRequestStatus(value, ContactRequestStatus.PENDING);
    }

    public static ContactRequestStatus parseRequestStatus(String value, ContactRequestStatus defaultValue) {
        return enumValue(ContactRequestStatus.class, value, defaultValue);
    }

    public static ContactStatus parseContactStatus(String value) {
        return parseContactStatus(value, ContactStatus.NORMAL);
    }

    public static ContactStatus parseContactStatus(String value, ContactStatus defaultValue) {
        return enumValue(ContactStatus.class, value, defaultValue);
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

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record ParsedString(String value, int nextIndex) {
    }

    private record ParsedValue(String value, int nextIndex) {
    }
}
