package org.pc.call;

public enum CallState {
    IDLE,
    OUTGOING,
    INCOMING,
    RINGING,
    CONNECTING,
    ACTIVE,
    ENDED,
    FAILED,
    REJECTED,
    MISSED
}
