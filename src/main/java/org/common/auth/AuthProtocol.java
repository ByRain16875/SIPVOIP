package org.common.auth;

import java.util.HashMap;
import java.util.Map;

public final class AuthProtocol {
    public static final String ACTION_LOGIN = "login";
    public static final String ACTION_REGISTER = "register";
    public static final String ACTION_CONFIGURE_SIP = "configureSip";

    private AuthProtocol() {
    }

    public static String request(String action, String username, String password) {
        return "{"
                + field("action", action) + ","
                + field("username", username) + ","
                + field("password", password)
                + "}";
    }

    public static String sipConfigureRequest(String username, String password, String sipUsername, String sipDomain, String sipPassword) {
        return "{"
                + field("action", ACTION_CONFIGURE_SIP) + ","
                + field("username", username) + ","
                + field("password", password) + ","
                + field("sipUsername", sipUsername) + ","
                + field("sipDomain", sipDomain) + ","
                + field("sipPassword", sipPassword)
                + "}";
    }

    public static String response(String action, boolean success, String message) {
        return response(action, success, message, 0L);
    }

    public static String response(String action, boolean success, String message, long userId) {
        return "{"
                + field("action", action) + ","
                + booleanField("success", success) + ","
                + field("message", message) + ","
                + numericField("userId", userId)
                + "}";
    }

    public static Map<String, String> parse(String json) {
        Map<String, String> values = new HashMap<>();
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

            String value;
            if (index < json.length() && json.charAt(index) == '"') {
                ParsedString parsedValue = readString(json, index);
                if (parsedValue == null) {
                    break;
                }
                value = parsedValue.value();
                index = parsedValue.nextIndex();
            } else {
                int valueStart = index;
                while (index < json.length() && json.charAt(index) != ',' && json.charAt(index) != '}') {
                    index++;
                }
                value = json.substring(valueStart, index).trim();
            }

            values.put(key.value(), value);
            index = skipWhitespace(json, index);
            if (index < json.length() && json.charAt(index) == ',') {
                index++;
            }
        }
        return values;
    }

    public static boolean success(Map<String, String> values) {
        return Boolean.parseBoolean(values.getOrDefault("success", "false"));
    }

    private static String field(String name, String value) {
        return quote(name) + ":" + quote(value == null ? "" : value);
    }

    private static String booleanField(String name, boolean value) {
        return quote(name) + ":" + value;
    }

    private static String numericField(String name, long value) {
        return quote(name) + ":" + value;
    }

    private static String quote(String value) {
        StringBuilder builder = new StringBuilder("\"");
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> builder.append("\\\"");
                case '\\' -> builder.append("\\\\");
                case '\b' -> builder.append("\\b");
                case '\f' -> builder.append("\\f");
                case '\n' -> builder.append("\\n");
                case '\r' -> builder.append("\\r");
                case '\t' -> builder.append("\\t");
                default -> builder.append(ch);
            }
        }
        return builder.append('"').toString();
    }

    private static ParsedString readString(String json, int index) {
        if (index >= json.length() || json.charAt(index) != '"') {
            return null;
        }
        StringBuilder builder = new StringBuilder();
        index++;
        while (index < json.length()) {
            char ch = json.charAt(index++);
            if (ch == '"') {
                return new ParsedString(builder.toString(), index);
            }
            if (ch == '\\' && index < json.length()) {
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
                builder.append(ch);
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
}
