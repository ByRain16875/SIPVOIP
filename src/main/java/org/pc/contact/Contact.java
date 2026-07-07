package org.pc.contact;

import java.util.Objects;

public class Contact {
    private final long userId;
    private final String username;
    private final String displayName;
    private final String remark;
    private final String avatarUrl;
    private final ContactStatus status;
    private final long addedAt;
    private final long updatedAt;

    public Contact() {
        this(0L, "", "", "", "", ContactStatus.NORMAL, 0L, 0L);
    }

    public Contact(
            long userId,
            String username,
            String displayName,
            String remark,
            String avatarUrl,
            ContactStatus status,
            long addedAt,
            long updatedAt
    ) {
        this.userId = userId;
        this.username = normalize(username);
        this.displayName = normalize(displayName);
        this.remark = normalize(remark);
        this.avatarUrl = normalize(avatarUrl);
        this.status = Objects.requireNonNull(status, "status");
        this.addedAt = addedAt;
        this.updatedAt = updatedAt;
    }

    public String displayTitle() {
        if (!remark.isBlank()) {
            return remark;
        }
        if (!displayName.isBlank()) {
            return displayName;
        }
        return username;
    }

    public boolean isBlocked() {
        return status == ContactStatus.BLOCKED;
    }

    public Contact withRemark(String remark) {
        return new Contact(
                userId,
                username,
                displayName,
                remark,
                avatarUrl,
                status,
                addedAt,
                System.currentTimeMillis()
        );
    }

    public Contact withStatus(ContactStatus status) {
        return new Contact(
                userId,
                username,
                displayName,
                remark,
                avatarUrl,
                status,
                addedAt,
                System.currentTimeMillis()
        );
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

    public String remark() {
        return remark;
    }

    public String getRemark() {
        return remark;
    }

    public String avatarUrl() {
        return avatarUrl;
    }

    public String getAvatarUrl() {
        return avatarUrl;
    }

    public ContactStatus status() {
        return status;
    }

    public ContactStatus getStatus() {
        return status;
    }

    public long addedAt() {
        return addedAt;
    }

    public long getAddedAt() {
        return addedAt;
    }

    public long updatedAt() {
        return updatedAt;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }

    @Override
    public String toString() {
        return "Contact{"
                + "userId=" + userId
                + ", username='" + username + '\''
                + ", displayName='" + displayName + '\''
                + ", status=" + status
                + ", addedAt=" + addedAt
                + ", updatedAt=" + updatedAt
                + '}';
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }
}
