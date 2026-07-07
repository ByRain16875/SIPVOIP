package org.pc.sip;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import org.pc.call.CallSession;
import org.pc.call.CallState;
import org.pc.call.CallType;

public class SipCallBridge {
    private final SipClient sipClient;
    private final Map<String, CallSession> callSessions;
    private Consumer<CallSession> incomingCallHandler = session -> { };
    private BiConsumer<CallSession, CallState> callStateHandler = (session, state) -> { };

    public SipCallBridge(SipClient sipClient) {
        this.sipClient = Objects.requireNonNull(sipClient, "sipClient");
        this.callSessions = new ConcurrentHashMap<>();
        this.sipClient.endpoint().onIncomingCall((sipCallId, fromUri, type) -> onSipIncomingCall(sipCallId, fromUri, type));
        this.sipClient.endpoint().onCallStateChanged(this::onSipCallStateChanged);
    }

    public CallSession startCall(long targetUserId, String targetSipUri, CallType type) {
        if (targetSipUri == null || targetSipUri.isBlank()) {
            throw new IllegalArgumentException("targetSipUri cannot be blank");
        }
        CallType callType = type == null ? CallType.AUDIO : type;
        String sipCallId = sipClient.makeCall(targetSipUri, callType == CallType.VIDEO);
        CallSession session = CallSession.outgoing(0L, targetUserId, callType, sipCallId);
        callSessions.put(sipCallId, session);
        return session;
    }

    public void answer(String callId) {
        CallSession session = requireSession(callId);
        sipClient.answerCall(callId, session.type() == CallType.VIDEO);
        onSipCallStateChanged(callId, CallState.ACTIVE);
    }

    public void hangup(String callId) {
        sipClient.hangupCall(callId);
        onSipCallStateChanged(callId, CallState.ENDED);
    }

    public void setMuted(String callId, boolean muted) {
        requireSession(callId);
        sipClient.setMuted(callId, muted);
    }

    public void setVideoTransmitEnabled(String callId, boolean enabled) {
        requireSession(callId);
        sipClient.setVideoTransmitEnabled(callId, enabled);
    }

    public void startAndRegister(org.pc.sip.SipAccountConfig config) {
        if (!sipClient.isStarted()) {
            sipClient.start();
        }
        sipClient.configure(config);
        sipClient.register();
    }

    public void shutdown() {
        sipClient.stop();
    }

    public void onSipIncomingCall(String sipCallId, String fromUri) {
        onSipIncomingCall(sipCallId, fromUri, CallType.AUDIO);
    }

    public void onSipIncomingCall(String sipCallId, String fromUri, CallType type) {
        CallSession session = CallSession.incoming(sipCallId, fromUri, type);
        callSessions.put(sipCallId, session);
        incomingCallHandler.accept(session);
    }

    public void onSipCallStateChanged(String sipCallId, CallState state) {
        CallSession session = callSessions.get(sipCallId);
        if (session == null) {
            return;
        }
        CallSession updatedSession = session.withState(state);
        callStateHandler.accept(updatedSession, state);
        if (state == CallState.ENDED || state == CallState.FAILED || state == CallState.REJECTED || state == CallState.MISSED) {
            callSessions.remove(sipCallId);
        } else {
            callSessions.put(sipCallId, updatedSession);
        }
    }

    public void onIncomingCall(Consumer<CallSession> handler) {
        incomingCallHandler = Objects.requireNonNull(handler, "handler");
    }

    public void onCallStateChanged(BiConsumer<CallSession, CallState> handler) {
        callStateHandler = Objects.requireNonNull(handler, "handler");
    }

    public Optional<CallSession> findBySipCallId(String sipCallId) {
        if (sipCallId == null || sipCallId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(callSessions.get(sipCallId));
    }

    private CallSession requireSession(String sipCallId) {
        return findBySipCallId(sipCallId)
                .orElseThrow(() -> new IllegalArgumentException("Unknown SIP call id: " + sipCallId));
    }
}
