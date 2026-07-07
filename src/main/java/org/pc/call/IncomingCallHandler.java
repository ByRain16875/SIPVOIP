package org.pc.call;

import java.util.Objects;
import java.util.function.Consumer;

public class IncomingCallHandler {
    private final CallService callService;
    private final Consumer<CallSession> showIncomingCallView;

    public IncomingCallHandler(CallService callService, Consumer<CallSession> showIncomingCallView) {
        this.callService = Objects.requireNonNull(callService, "callService");
        this.showIncomingCallView = Objects.requireNonNull(showIncomingCallView, "showIncomingCallView");
    }

    public void onIncomingCall(CallSession session) {
        callService.receiveIncomingCall(session);
        showIncomingCallView.accept(session);
    }

    public void accept(CallSession session) {
        callService.acceptCall(requireSession(session).callId());
    }

    public void reject(CallSession session) {
        callService.rejectCall(requireSession(session).callId());
    }

    public void timeout(CallSession session) {
        callService.rejectCall(requireSession(session).callId());
    }

    private CallSession requireSession(CallSession session) {
        return Objects.requireNonNull(session, "session");
    }
}
