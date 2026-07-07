package org.pc.contact;

import java.util.Objects;

public class ContactRequest {
    private final String requestId;
    private final long fromUserId;
    private final String fromUsername;
    private final long toUserId;
    private final String remark;
    private final ContactRequestStatus status;
    private final long createdAt;
    private final long handledAt;

    public ContactRequest() {
        this("", 0L, "", 0L, "", ContactRequestStatus.PENDING, 0L, 0L);
    }

    public ContactRequest(
            String requestId,
            long fromUserId,
            String fromUsername,
            long toUserId,
            String remark,
            ContactRequestStatus status,
            long createdAt,
            long handledAt
    ) {
        this.requestId = normalize(requestId);
        this.fromUserId = fromUserId;
        this.fromUsername = normalize(fromUsername);
        this.toUserId = toUserId;
        this.remark = normalize(remark);
        this.status = Objects.requireNonNull(status, "status");
        this.createdAt = createdAt;
        this.handledAt = handledAt;
    }

    public boolean isPending() {
        return status == ContactRequestStatus.PENDING;
    }

    public ContactRequest accepted(long handledAt) {
        return new ContactRequest(
                requestId,
                fromUserId,
                fromUsername,
                toUserId,
                remark,
                ContactRequestStatus.ACCEPTED,
                createdAt,
                handledAt
        );
    }

    public ContactRequest rejected(long handledAt) {
        return new ContactRequest(
                requestId,
                fromUserId,
                fromUsername,
                toUserId,
                remark,
                ContactRequestStatus.REJECTED,
                createdAt,
                handledAt
        );
    }

    public String requestId() {
        return requestId;
    }

    public String getRequestId() {
        return requestId;
    }

    public long fromUserId() {
        return fromUserId;
    }

    public long getFromUserId() {
        return fromUserId;
    }

    public String fromUsername() {
        return fromUsername;
    }

    public String getFromUsername() {
        return fromUsername;
    }

    public long toUserId() {
        return toUserId;
    }

    public long getToUserId() {
        return toUserId;
    }

    public String remark() {
        return remark;
    }

    public String getRemark() {
        return remark;
    }

    public ContactRequestStatus status() {
        return status;
    }

    public ContactRequestStatus getStatus() {
        return status;
    }

    public long createdAt() {
        return createdAt;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public long handledAt() {
        return handledAt;
    }

    public long getHandledAt() {
        return handledAt;
    }

    @Override
    public String toString() {
        return "ContactRequest{"
                + "requestId='" + requestId + '\''
                + ", fromUserId=" + fromUserId
                + ", fromUsername='" + fromUsername + '\''
                + ", toUserId=" + toUserId
                + ", status=" + status
                + ", createdAt=" + createdAt
                + ", handledAt=" + handledAt
                + '}';
    }

    private static String normalize(String value) {
        return value == null ? "" : value;
    }
}
