package org.common.websocket;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public class WsEnvelope {
    private String eventType;
    private String payload;
    private String traceId;
    private long timestamp;

    public WsEnvelope() {
        this("", "", UUID.randomUUID().toString(), System.currentTimeMillis());
    }

    public WsEnvelope(String eventType, String payload, String traceId, long timestamp) {
        this.eventType = eventType == null ? "" : eventType;
        this.payload = payload == null ? "" : payload;
        this.traceId = traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
        this.timestamp = timestamp <= 0 ? System.currentTimeMillis() : timestamp;
    }

    public static WsEnvelope of(String eventType, String payload) {
        return new WsEnvelope(eventType, payload, UUID.randomUUID().toString(), System.currentTimeMillis());
    }

    public static WsEnvelope parse(String json) {
        Map<String, String> values = parseObject(json);
        String eventType = firstNonBlank(values.get("eventType"), values.get("type"), values.get("event"));
        String payload = values.getOrDefault("payload", "");
        String traceId = values.get("traceId");
        long timestamp = parseLong(values.get("timestamp"), System.currentTimeMillis());
        return new WsEnvelope(eventType, payload, traceId, timestamp);
    }

    public String toJson() {
        return "{"
                + field("eventType", eventType) + ","
                + field("payload", payload) + ","
                + field("traceId", traceId) + ","
                + numericField("timestamp", timestamp)
                + "}";
    }

    public String eventType() {
        return eventType;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType == null ? "" : eventType;
    }

    public String payload() {
        return payload;
    }

    public String getPayload() {
        return payload;
    }

    public void setPayload(String payload) {
        this.payload = payload == null ? "" : payload;
    }

    public String traceId() {
        return traceId;
    }

    public String getTraceId() {
        return traceId;
    }

    public void setTraceId(String traceId) {
        this.traceId = traceId == null || traceId.isBlank() ? UUID.randomUUID().toString() : traceId;
    }

    public long timestamp() {
        return timestamp;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp <= 0 ? System.currentTimeMillis() : timestamp;
    }

    @Override
    public String toString() {
        return toJson();
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof WsEnvelope that)) {
            return false;
        }
        return timestamp == that.timestamp
                && Objects.equals(eventType, that.eventType)
                && Objects.equals(payload, that.payload)
                && Objects.equals(traceId, that.traceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(eventType, payload, traceId, timestamp);
    }

    private static Map<String, String> parseObject(String json) {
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

    private static int skipWhitespace(String value, int index) {
        while (index < value.length() && Character.isWhitespace(value.charAt(index))) {
            index++;
        }
        return index;
    }

    private static long parseLong(String value, long defaultValue) {
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException exception) {
            return defaultValue;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }

    private static String field(String name, String value) {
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

    private record ParsedString(String value, int nextIndex) {
    }

    private record ParsedValue(String value, int nextIndex) {
    }
}
