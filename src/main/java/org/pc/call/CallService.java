package org.pc.call;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import org.common.call.CallSignalProtocol;
import org.common.websocket.WsEnvelope;
import org.pc.session.UserSession;
import org.pc.sip.SipCallBridge;
import org.pc.sip.SipClient;
import org.pc.websocket.RealtimeWebSocketClient;

public class CallService {
    private final SipCallBridge sipCallBridge;
    private final RealtimeWebSocketClient realtimeClient;
    private final MediaDeviceService mediaDeviceService;
    private CallSession currentCallSession;
    private final UserSession session;
    private final CopyOnWriteArrayList<Consumer<CallSession>> callStateListeners = new CopyOnWriteArrayList<>();
    private boolean muted;
    private boolean cameraEnabled = true;

    public CallService() {
        this(
                new SipCallBridge(new SipClient()),
                new RealtimeWebSocketClient(),
                new MediaDeviceService(),
                new UserSession(0L, "anonymous", "Anonymous", "", null)
        );
    }

    public CallService(
            SipCallBridge sipCallBridge,
            RealtimeWebSocketClient realtimeClient,
            MediaDeviceService mediaDeviceService,
            UserSession session
    ) {
        this.sipCallBridge = Objects.requireNonNull(sipCallBridge, "sipCallBridge");
        this.realtimeClient = Objects.requireNonNull(realtimeClient, "realtimeClient");
        this.mediaDeviceService = Objects.requireNonNull(mediaDeviceService, "mediaDeviceService");
        this.session = Objects.requireNonNull(session, "session");
        this.mediaDeviceService.refreshDevices();
        this.sipCallBridge.onIncomingCall(this::receiveIncomingCall);
        this.sipCallBridge.onCallStateChanged(this::updateFromSipState);
    }

    public void startSipRegistration() {
        if (!session.hasSipConfigured()) {
            return;
        }
        sipCallBridge.startAndRegister(session.sipAccountConfig());
    }

    public void shutdown() {
        sipCallBridge.shutdown();
    }

    public CompletableFuture<CallSession> startAudioCall(long targetUserId) {
        return startCall(targetUserId, CallType.AUDIO);
    }

    public CompletableFuture<CallSession> startVideoCall(long targetUserId) {
        return startCall(targetUserId, CallType.VIDEO);
    }

    public synchronized void receiveIncomingCall(CallSession incomingSession) {
        Objects.requireNonNull(incomingSession, "incomingSession");
        ensureCanStartCall();
        currentCallSession = incomingSession;
        sendCallState(currentCallSession);
        notifyCallState(currentCallSession);
    }

    public synchronized void acceptCall(String callId) {
        CallSession callSession = requireCurrentCall(callId);
        sipCallBridge.answer(callSession.sipCallId());
        currentCallSession = callSession.withState(CallState.ACTIVE);
        realtimeClient.sendEnvelope(WsEnvelope.of(
                CallSignalProtocol.CALL_ACCEPT,
                CallSignalProtocol.actionPayload(currentCallSession.callId(), session.userId(), currentCallSession.sipCallId())
        ));
        sendCallState(currentCallSession);
        notifyCallState(currentCallSession);
    }

    public synchronized void rejectCall(String callId) {
        CallSession callSession = requireCurrentCall(callId);
        sipCallBridge.hangup(callSession.sipCallId());
        currentCallSession = callSession.withState(CallState.REJECTED);
        realtimeClient.sendEnvelope(WsEnvelope.of(
                CallSignalProtocol.CALL_REJECT,
                CallSignalProtocol.actionPayload(currentCallSession.callId(), session.userId(), currentCallSession.sipCallId())
        ));
        notifyCallState(currentCallSession);
        clearIfTerminal();
    }

    public synchronized void hangup(String callId) {
        CallSession callSession = requireCurrentCall(callId);
        sipCallBridge.hangup(callSession.sipCallId());
        currentCallSession = callSession.withState(CallState.ENDED);
        realtimeClient.sendEnvelope(WsEnvelope.of(
                CallSignalProtocol.CALL_HANGUP,
                CallSignalProtocol.actionPayload(currentCallSession.callId(), session.userId(), currentCallSession.sipCallId())
        ));
        notifyCallState(currentCallSession);
        clearIfTerminal();
    }

    public void toggleMute(boolean muted) {
        this.muted = muted;
        currentCall().ifPresent(callSession -> sipCallBridge.setMuted(callSession.sipCallId(), muted));
    }

    public void toggleCamera(boolean enabled) {
        cameraEnabled = enabled;
        currentCall().filter(callSession -> callSession.type() == CallType.VIDEO)
                .ifPresent(callSession -> sipCallBridge.setVideoTransmitEnabled(callSession.sipCallId(), enabled));
    }

    public void switchCamera(String deviceId) {
        mediaDeviceService.selectCamera(deviceId);
        cameraEnabled = true;
    }

    public synchronized Optional<CallSession> currentCall() {
        return Optional.ofNullable(currentCallSession);
    }

    public MediaDeviceService mediaDeviceService() {
        return mediaDeviceService;
    }

    public boolean muted() {
        return muted;
    }

    public boolean cameraEnabled() {
        return cameraEnabled;
    }

    public void addCallStateListener(Consumer<CallSession> listener) {
        callStateListeners.add(Objects.requireNonNull(listener, "listener"));
    }

    public void removeCallStateListener(Consumer<CallSession> listener) {
        callStateListeners.remove(listener);
    }

    private CompletableFuture<CallSession> startCall(long targetUserId, CallType type) {
        if (targetUserId <= 0L) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("targetUserId must be positive"));
        }
        return CompletableFuture.supplyAsync(() -> {
            synchronized (this) {
                ensureCanStartCall();
                cameraEnabled = true;
                String targetSipUri = targetSipUri(targetUserId);
                CallSession sipSession = sipCallBridge.startCall(targetUserId, targetSipUri, type);
                currentCallSession = new CallSession(
                        sipSession.callId(),
                        session.userId(),
                        targetUserId,
                        type,
                        CallState.OUTGOING,
                        sipSession.startedAt(),
                        sipSession.acceptedAt(),
                        sipSession.endedAt(),
                        sipSession.sipCallId(),
                        sipSession.remoteUri()
                );
                realtimeClient.sendEnvelope(WsEnvelope.of(
                        CallSignalProtocol.CALL_INVITE,
                        CallSignalProtocol.invitePayload(currentCallSession)
                ));
                notifyCallState(currentCallSession);
                return currentCallSession;
            }
        });
    }

    private synchronized void updateFromSipState(CallSession sipSession, CallState state) {
        if (sipSession == null) {
            return;
        }
        if (currentCallSession == null || currentCallSession.sipCallId().equals(sipSession.sipCallId())) {
            CallSession baseSession = currentCallSession == null ? sipSession : currentCallSession;
            currentCallSession = baseSession.withState(state);
            sendCallState(currentCallSession);
            notifyCallState(currentCallSession);
            clearIfTerminalAndNotify();
        }
    }

    private void ensureCanStartCall() {
        if (currentCallSession != null && !isTerminal(currentCallSession.state())) {
            throw new IllegalStateException("Another call is already in progress");
        }
    }

    private CallSession requireCurrentCall(String callId) {
        if (callId == null || callId.isBlank()) {
            throw new IllegalArgumentException("callId cannot be blank");
        }
        if (currentCallSession == null) {
            throw new IllegalStateException("No current call");
        }
        if (!callId.equals(currentCallSession.callId()) && !callId.equals(currentCallSession.sipCallId())) {
            throw new IllegalArgumentException("Call id does not match current call");
        }
        return currentCallSession;
    }

    private String targetSipUri(long targetUserId) {
        if (!session.hasSipConfigured()) {
            throw new IllegalStateException("Current user has no SIP account configured");
        }
        return "sip:" + targetUserId + "@" + session.sipAccountConfig().sipDomain();
    }

    private void sendCallState(CallSession callSession) {
        realtimeClient.sendEnvelope(WsEnvelope.of(CallSignalProtocol.CALL_STATE, CallSignalProtocol.statePayload(callSession)));
    }

    private void clearIfTerminal() {
        if (currentCallSession != null && isTerminal(currentCallSession.state())) {
            sendCallState(currentCallSession);
            currentCallSession = null;
        }
    }

    private void clearIfTerminalAndNotify() {
        if (currentCallSession != null && isTerminal(currentCallSession.state())) {
            currentCallSession = null;
            notifyCallState(null);
        }
    }

    private void notifyCallState(CallSession callSession) {
        for (Consumer<CallSession> listener : callStateListeners) {
            listener.accept(callSession);
        }
    }

    private static boolean isTerminal(CallState state) {
        return state == CallState.ENDED || state == CallState.FAILED || state == CallState.REJECTED || state == CallState.MISSED;
    }
}
