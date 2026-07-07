package org.common.group;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.pc.group.Group;
import org.pc.group.GroupMember;
import org.pc.group.GroupRole;

public final class GroupProtocol {
    public static final String GROUP_CREATE = "group.create";
    public static final String GROUP_CREATED = "group.created";
    public static final String GROUP_UPDATED = "group.updated";
    public static final String GROUP_RENAME = "group.rename";
    public static final String GROUP_RENAMED = "group.renamed";
    public static final String GROUP_DISMISS = "group.dismiss";
    public static final String GROUP_DISMISSED = "group.dismissed";
    public static final String GROUP_QUIT = "group.quit";

    public static final String GROUP_MEMBER_INVITE = "group.member.invite";
    public static final String GROUP_MEMBER_INVITED = "group.member.invited";
    public static final String GROUP_MEMBER_JOINED = "group.member.joined";
    public static final String GROUP_MEMBER_REMOVE = "group.member.remove";
    public static final String GROUP_MEMBER_REMOVED = "group.member.removed";
    public static final String GROUP_MEMBER_LEFT = "group.member.left";

    public static final String FIELD_GROUP_ID = "groupId";
    public static final String FIELD_CONVERSATION_ID = "conversationId";
    public static final String FIELD_GROUP_NAME = "groupName";
    public static final String FIELD_NAME = "name";
    public static final String FIELD_AVATAR_URL = "avatarUrl";
    public static final String FIELD_AVATAR_PATH = "avatarPath";
    public static final String FIELD_OWNER_ID = "ownerId";
    public static final String FIELD_MEMBER_COUNT = "memberCount";
    public static final String FIELD_MEMBER_IDS = "memberIds";
    public static final String FIELD_USER_ID = "userId";
    public static final String FIELD_MEMBER_ID = "memberId";
    public static final String FIELD_USERNAME = "username";
    public static final String FIELD_DISPLAY_NAME = "displayName";
    public static final String FIELD_GROUP_NICKNAME = "groupNickname";
    public static final String FIELD_ROLE = "role";
    public static final String FIELD_CREATED_AT = "createdAt";
    public static final String FIELD_UPDATED_AT = "updatedAt";
    public static final String FIELD_JOINED_AT = "joinedAt";

    private GroupProtocol() {
    }

    public static boolean isGroupEvent(String eventType) {
        return GROUP_CREATE.equals(eventType)
                || GROUP_CREATED.equals(eventType)
                || GROUP_UPDATED.equals(eventType)
                || GROUP_RENAME.equals(eventType)
                || GROUP_RENAMED.equals(eventType)
                || GROUP_DISMISS.equals(eventType)
                || GROUP_DISMISSED.equals(eventType)
                || GROUP_QUIT.equals(eventType)
                || GROUP_MEMBER_INVITE.equals(eventType)
                || GROUP_MEMBER_INVITED.equals(eventType)
                || GROUP_MEMBER_JOINED.equals(eventType)
                || GROUP_MEMBER_REMOVE.equals(eventType)
                || GROUP_MEMBER_REMOVED.equals(eventType)
                || GROUP_MEMBER_LEFT.equals(eventType);
    }

    public static String createGroupPayload(Group group, List<GroupMember> members, String avatarPath) {
        Objects.requireNonNull(group, "group");
        return "{"
                + jsonField(FIELD_GROUP_ID, group.groupId()) + ","
                + jsonField(FIELD_GROUP_NAME, group.name()) + ","
                + jsonField(FIELD_AVATAR_PATH, avatarPath) + ","
                + numericField(FIELD_OWNER_ID, group.ownerId()) + ","
                + numericField(FIELD_MEMBER_COUNT, group.memberCount()) + ","
                + jsonField(FIELD_MEMBER_IDS, joinMemberIds(members)) + ","
                + numericField(FIELD_CREATED_AT, group.createdAt())
                + "}";
    }

    public static String groupPayload(Group group) {
        Objects.requireNonNull(group, "group");
        return "{"
                + jsonField(FIELD_GROUP_ID, group.groupId()) + ","
                + jsonField(FIELD_NAME, group.name()) + ","
                + jsonField(FIELD_GROUP_NAME, group.name()) + ","
                + jsonField(FIELD_AVATAR_URL, group.avatarUrl()) + ","
                + numericField(FIELD_OWNER_ID, group.ownerId()) + ","
                + numericField(FIELD_MEMBER_COUNT, group.memberCount()) + ","
                + numericField(FIELD_CREATED_AT, group.createdAt()) + ","
                + numericField(FIELD_UPDATED_AT, group.updatedAt())
                + "}";
    }

    public static String groupPayload(String groupId) {
        return "{" + jsonField(FIELD_GROUP_ID, groupId) + "}";
    }

    public static Group groupFromPayload(String payload) {
        return groupFromPayload(payload, 0L);
    }

    public static Group groupFromPayload(String payload, long defaultOwnerId) {
        Map<String, String> values = parse(payload);
        String groupId = firstNonBlank(values.get(FIELD_GROUP_ID), extractGroupId(values.get(FIELD_CONVERSATION_ID)));
        return groupFromPayload(values, groupId, defaultOwnerId);
    }

    public static Group groupFromPayload(Map<String, String> values, String defaultGroupId, long defaultOwnerId) {
        Objects.requireNonNull(values, "values");
        String groupId = firstNonBlank(values.get(FIELD_GROUP_ID), defaultGroupId);
        if (isBlank(groupId)) {
            return null;
        }
        long now = System.currentTimeMillis();
        long createdAt = parseLong(values.get(FIELD_CREATED_AT), now);
        return new Group(
                groupId,
                firstNonBlank(values.get(FIELD_NAME), values.get(FIELD_GROUP_NAME)),
                values.get(FIELD_AVATAR_URL),
                parseLong(values.get(FIELD_OWNER_ID), defaultOwnerId),
                parseInt(values.get(FIELD_MEMBER_COUNT), 0),
                createdAt,
                parseLong(values.get(FIELD_UPDATED_AT), createdAt)
        );
    }

    public static String renamePayload(String groupId, String name) {
        return "{"
                + jsonField(FIELD_GROUP_ID, groupId) + ","
                + jsonField(FIELD_NAME, name)
                + "}";
    }

    public static String memberIdsPayload(String groupId, List<Long> memberIds) {
        return "{"
                + jsonField(FIELD_GROUP_ID, groupId) + ","
                + jsonField(FIELD_MEMBER_IDS, joinIds(memberIds))
                + "}";
    }

    public static String memberPayload(GroupMember member) {
        Objects.requireNonNull(member, "member");
        return "{"
                + jsonField(FIELD_GROUP_ID, member.groupId()) + ","
                + numericField(FIELD_USER_ID, member.userId()) + ","
                + jsonField(FIELD_USERNAME, member.username()) + ","
                + jsonField(FIELD_DISPLAY_NAME, member.displayName()) + ","
                + jsonField(FIELD_GROUP_NICKNAME, member.groupNickname()) + ","
                + jsonField(FIELD_ROLE, enumName(member.role())) + ","
                + numericField(FIELD_JOINED_AT, member.joinedAt())
                + "}";
    }

    public static GroupMember memberFromPayload(String payload) {
        return memberFromPayload(payload, "");
    }

    public static GroupMember memberFromPayload(String payload, String defaultGroupId) {
        return memberFromPayload(parse(payload), defaultGroupId);
    }

    public static GroupMember memberFromPayload(Map<String, String> values, String defaultGroupId) {
        Objects.requireNonNull(values, "values");
        String groupId = firstNonBlank(values.get(FIELD_GROUP_ID), defaultGroupId);
        long userId = parseLong(firstNonBlank(values.get(FIELD_USER_ID), values.get(FIELD_MEMBER_ID)), 0L);
        if (isBlank(groupId) || userId <= 0) {
            return null;
        }
        return new GroupMember(
                groupId,
                userId,
                values.get(FIELD_USERNAME),
                values.get(FIELD_DISPLAY_NAME),
                values.get(FIELD_GROUP_NICKNAME),
                parseRole(values.get(FIELD_ROLE), GroupRole.MEMBER),
                parseLong(values.get(FIELD_JOINED_AT), System.currentTimeMillis())
        );
    }

    public static String userPayload(String groupId, long userId) {
        return "{"
                + jsonField(FIELD_GROUP_ID, groupId) + ","
                + numericField(FIELD_USER_ID, userId)
                + "}";
    }

    public static List<Long> memberIdsFromPayload(String payload) {
        return parseIds(parse(payload).get(FIELD_MEMBER_IDS));
    }

    public static GroupRole parseRole(String value) {
        return parseRole(value, GroupRole.MEMBER);
    }

    public static GroupRole parseRole(String value, GroupRole defaultValue) {
        return enumValue(GroupRole.class, value, defaultValue);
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

    public static List<Long> parseIds(String ids) {
        List<Long> values = new ArrayList<>();
        if (isBlank(ids)) {
            return values;
        }

        String normalized = ids.trim();
        if (normalized.startsWith("[") && normalized.endsWith("]")) {
            normalized = normalized.substring(1, normalized.length() - 1);
        }
        if (normalized.isBlank()) {
            return values;
        }

        for (String item : normalized.split(",")) {
            String value = unquote(item.trim());
            long id = parseLong(value, 0L);
            if (id > 0) {
                values.add(id);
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

    private static String joinMemberIds(List<GroupMember> members) {
        if (members == null) {
            return "";
        }
        return members.stream()
                .map(member -> Long.toString(member.userId()))
                .reduce((left, right) -> left + "," + right)
                .orElse("");
    }

    private static String joinIds(List<Long> ids) {
        if (ids == null) {
            return "";
        }
        return ids.stream()
                .filter(id -> id != null && id > 0)
                .map(String::valueOf)
                .reduce((left, right) -> left + "," + right)
                .orElse("");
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

    private static int parseInt(String value, int defaultValue) {
        if (isBlank(value)) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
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
        return isBlank(first) ? (second == null ? "" : second) : first;
    }

    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return value.substring(1, value.length() - 1);
        }
        return value;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private record ParsedString(String value, int nextIndex) {
    }

    private record ParsedValue(String value, int nextIndex) {
    }
}
