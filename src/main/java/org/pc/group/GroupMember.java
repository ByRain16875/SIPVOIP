package org.pc.group;

import java.util.Objects;

public class GroupMember {
    private final String groupId;
    private final long userId;
    private final String username;
    private final String displayName;
    private final String groupNickname;
    private final GroupRole role;
    private final long joinedAt;

    public GroupMember() {
        this("", 0L, "", "", "", GroupRole.MEMBER, 0L);
    }

    public GroupMember(
            String groupId,
            long userId,
            String username,
            String displayName,
            String groupNickname,
            GroupRole role,
            long joinedAt
    ) {
        this.groupId = normalize(groupId);
        this.userId = userId;
        this.username = normalize(username);
        this.displayName = normalize(displayName);
        this.groupNickname = normalize(groupNickname);
        this.role = Objects.requireNonNull(role, "role");
        this.joinedAt = joinedAt;
    }

    public boolean isOwner() {
        return role == GroupRole.OWNER;
    }

    public boolean isAdmin() {
        return role == GroupRole.ADMIN || role == GroupRole.OWNER;
    }

    public String displayTitle() {
        if (!groupNickname.isBlank()) {
            return groupNickname;
        }
        if (!displayName.isBlank()) {
            return displayName;
        }
        return username;
    }

    public GroupMember withRole(GroupRole role) {
        return new GroupMember(groupId, userId, username, displayName, groupNickname, role, joinedAt);
    }

    public String groupId() {
        return groupId;
    }

    public String getGroupId() {
        return groupId;
    }

    public long userId() {
        return userId;
    }

    public long getUserId() {
        return userId;
    }

    public String username() {
        return username;
    }

    public String getUsername() {
        return username;
    }

    public String displayName() {
        return displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String groupNickname() {
        return groupNickname;
    }

    public String getGroupNickname() {
        return groupNickname;
    }

    public GroupRole role() {
        return role;
    }

    public GroupRole getRole() {
        return role;
    }

    public long joinedAt() {
        return joinedAt;
    }

    public long getJoinedAt() {
        return joinedAt;
    }

    @Override
    public String toString() {
        return "GroupMember{"
                + "groupId='" + groupId + '\''
                + ", userId=" + userId
                + ", username='" + username + '\''
                + ", role=" + role
                + ", joinedAt=" + joinedAt
                + '}';
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }
}
