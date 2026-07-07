package org.pc.group;

import java.util.Objects;

public class Group {
    private final String groupId;
    private final String name;
    private final String avatarUrl;
    private final long ownerId;
    private final int memberCount;
    private final long createdAt;
    private final long updatedAt;

    public Group() {
        this("", "", "", 0L, 0, 0L, 0L);
    }

    public Group(
            String groupId,
            String name,
            String avatarUrl,
            long ownerId,
            int memberCount,
            long createdAt,
            long updatedAt
    ) {
        this.groupId = normalize(groupId);
        this.name = normalize(name);
        this.avatarUrl = normalize(avatarUrl);
        this.ownerId = ownerId;
        this.memberCount = Math.max(memberCount, 0);
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public boolean isOwner(long userId) {
        return ownerId == userId;
    }

    public Group withName(String name) {
        return new Group(groupId, name, avatarUrl, ownerId, memberCount, createdAt, System.currentTimeMillis());
    }

    public Group withMemberCount(int memberCount) {
        return new Group(groupId, name, avatarUrl, ownerId, memberCount, createdAt, System.currentTimeMillis());
    }

    public String groupId() {
        return groupId;
    }

    public String getGroupId() {
        return groupId;
    }

    public String name() {
        return name;
    }

    public String getName() {
        return name;
    }

    public String avatarUrl() {
        return avatarUrl;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public long ownerId() {
        return ownerId;
    }

    public long getOwnerId() {
        return ownerId;
    }

    public int memberCount() {
        return memberCount;
    }

    public int getMemberCount() {
        return memberCount;
    }

    public long createdAt() {
        return createdAt;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long updatedAt() {
        return updatedAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public String toString() {
        return "Group{"
                + "groupId='" + groupId + '\''
                + ", name='" + name + '\''
                + ", ownerId=" + ownerId
                + ", memberCount=" + memberCount
                + ", updatedAt=" + updatedAt
                + '}';
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof Group group)) {
            return false;
        }
        return Objects.equals(groupId, group.groupId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(groupId);
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }
}
