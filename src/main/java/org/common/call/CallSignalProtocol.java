package org.common.call;

import java.util.Locale;
import org.pc.call.CallSession;
import org.pc.call.CallState;
import org.pc.call.CallType;

public final class CallSignalProtocol {
    public static final String CALL_INVITE = "call.invite";
    public static final String CALL_ACCEPT = "call.accept";
    public static final String CALL_REJECT = "call.reject";
    public static final String CALL_HANGUP = "call.hangup";
    public static final String CALL_STATE = "call.state";

    private CallSignalProtocol() {
    }

    public static String invitePayload(CallSession session) {
        return "{"
                + jsonField("callId", session.callId()) + ","
                + numericField("callerId", session.callerId()) + ","
                + numericField("calleeId", session.calleeId()) + ","
                + jsonField("type", session.type().name()) + ","
                + jsonField("state", session.state().name()) + ","
                + jsonField("sipCallId", session.sipCallId()) + ","
                + numericField("startedAt", session.startedAt())
                + "}";
    }

    public static String actionPayload(String callId, long userId, String sipCallId) {
        return "{"
                + jsonField("callId", callId) + ","
                + numericField("userId", userId) + ","
                + jsonField("sipCallId", sipCallId)
                + "}";
    }

    public static String statePayload(CallSession session) {
        return "{"
                + jsonField("callId", session.callId()) + ","
                + jsonField("sipCallId", session.sipCallId()) + ","
                + jsonField("state", session.state().name()) + ","
                + numericField("acceptedAt", session.acceptedAt()) + ","
                + numericField("endedAt", session.endedAt())
                + "}";
    }

    public static CallType parseType(String value) {
        if (value == null || value.isBlank()) {
            return CallType.AUDIO;
        }
        return CallType.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    public static CallState parseState(String value) {
        if (value == null || value.isBlank()) {
            return CallState.IDLE;
        }
        return CallState.valueOf(value.trim().toUpperCase(Locale.ROOT));
    }

    private static String jsonField(String name, String value) {
        return quote(name) + ":" + quote(value == null ? "" : value);
    }

    private static String numericField(String name, long value) {
        return quote(name) + ":" + value;
    }

    private static String quote(String value) {
        return "\"" + escape(value) + "\"";
    }

    private static String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
