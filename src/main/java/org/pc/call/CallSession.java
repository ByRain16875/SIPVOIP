package org.pc.call;

import java.util.Objects;
import java.util.UUID;

public class CallSession {
    private final String callId;
    private final long callerId;
    private final long calleeId;
    private final CallType type;
    private final CallState state;
    private final long startedAt;
    private final long acceptedAt;
    private final long endedAt;
    private final String sipCallId;
    private final String remoteUri;

    public CallSession(
            String callId,
            long callerId,
            long calleeId,
            CallType type,
            CallState state,
            long startedAt,
            long acceptedAt,
            long endedAt,
            String sipCallId
    ) {
        this(callId, callerId, calleeId, type, state, startedAt, acceptedAt, endedAt, sipCallId, "");
    }

    public CallSession(
            String callId,
            long callerId,
            long calleeId,
            CallType type,
            CallState state,
            long startedAt,
            long acceptedAt,
            long endedAt,
            String sipCallId,
            String remoteUri
    ) {
        this.callId = requireText(callId, "callId");
        this.callerId = callerId;
        this.calleeId = calleeId;
        this.type = Objects.requireNonNull(type, "type");
        this.state = Objects.requireNonNull(state, "state");
        this.startedAt = startedAt;
        this.acceptedAt = acceptedAt;
        this.endedAt = endedAt;
        this.sipCallId = requireText(sipCallId, "sipCallId");
        this.remoteUri = remoteUri == null ? "" : remoteUri;
    }

    public static CallSession outgoing(long callerId, long calleeId, CallType type, String sipCallId) {
        return new CallSession(newCallId(), callerId, calleeId, type, CallState.OUTGOING, System.currentTimeMillis(), 0L, 0L, sipCallId);
    }

    public static CallSession outgoing(long calleeId, CallType type, String sipCallId) {
        return outgoing(0L, calleeId, type, sipCallId);
    }

    public static CallSession incoming(String sipCallId, String fromUri) {
        return incoming(sipCallId, fromUri, CallType.AUDIO);
    }

    public static CallSession incoming(String sipCallId, String fromUri, CallType type) {
        return new CallSession(newCallId(), 0L, 0L, type == null ? CallType.AUDIO : type, CallState.INCOMING, System.currentTimeMillis(), 0L, 0L, sipCallId, fromUri);
    }

    public boolean isIncoming(long currentUserId) {
        return state == CallState.INCOMING || calleeId == currentUserId;
    }

    public boolean isActive() {
        return state == CallState.ACTIVE;
    }

    public CallSession withState(CallState newState) {
        Objects.requireNonNull(newState, "newState");
        long now = System.currentTimeMillis();
        long nextAcceptedAt = acceptedAt;
        long nextEndedAt = endedAt;
        if (newState == CallState.ACTIVE && nextAcceptedAt == 0L) {
            nextAcceptedAt = now;
        }
        if (isTerminal(newState) && nextEndedAt == 0L) {
            nextEndedAt = now;
        }
        return new CallSession(callId, callerId, calleeId, type, newState, startedAt, nextAcceptedAt, nextEndedAt, sipCallId, remoteUri);
    }

    public CallSession changeState(CallState newState) {
        return withState(newState);
    }

    public long durationSeconds() {
        long from = acceptedAt > 0L ? acceptedAt : startedAt;
        long to = endedAt > 0L ? endedAt : System.currentTimeMillis();
        if (from <= 0L || to <= from) {
            return 0L;
        }
        return (to - from) / 1000L;
    }

    public String callId() {
        return callId;
    }

    public long callerId() {
        return callerId;
    }

    public long calleeId() {
        return calleeId;
    }

    public CallType type() {
        return type;
    }

    public CallState state() {
        return state;
    }

    public long startedAt() {
        return startedAt;
    }

    public long acceptedAt() {
        return acceptedAt;
    }

    public long endedAt() {
        return endedAt;
    }

    public String sipCallId() {
        return sipCallId;
    }

    public String remoteUri() {
        return remoteUri;
    }

    private static String newCallId() {
        return UUID.randomUUID().toString();
    }

    private static boolean isTerminal(CallState state) {
        return state == CallState.ENDED || state == CallState.FAILED || state == CallState.REJECTED || state == CallState.MISSED;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }
}
