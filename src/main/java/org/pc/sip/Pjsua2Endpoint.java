package org.pc.sip;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import org.pc.call.CallState;
import org.pc.call.CallType;
import org.pjsip.pjsua2.Account;
import org.pjsip.pjsua2.AccountConfig;
import org.pjsip.pjsua2.AuthCredInfo;
import org.pjsip.pjsua2.AuthCredInfoVector;
import org.pjsip.pjsua2.AudioMedia;
import org.pjsip.pjsua2.Call;
import org.pjsip.pjsua2.CallInfo;
import org.pjsip.pjsua2.CallMediaInfo;
import org.pjsip.pjsua2.CallMediaInfoVector;
import org.pjsip.pjsua2.CallOpParam;
import org.pjsip.pjsua2.CallSetting;
import org.pjsip.pjsua2.CallVidSetStreamParam;
import org.pjsip.pjsua2.Endpoint;
import org.pjsip.pjsua2.EpConfig;
import org.pjsip.pjsua2.OnCallMediaStateParam;
import org.pjsip.pjsua2.OnCallStateParam;
import org.pjsip.pjsua2.OnIncomingCallParam;
import org.pjsip.pjsua2.OnRegStateParam;
import org.pjsip.pjsua2.StringVector;
import org.pjsip.pjsua2.TransportConfig;
import org.pjsip.pjsua2.pjmedia_type;
import org.pjsip.pjsua2.pjsua_call_media_status;
import org.pjsip.pjsua2.pjsua_call_vid_strm_op;
import org.pjsip.pjsua2.pjsip_inv_state;
import org.pjsip.pjsua2.pjsip_status_code;
import org.pjsip.pjsua2.pjsip_transport_type_e;

public class Pjsua2Endpoint {
    private Endpoint endpoint;
    private Account account;
    private boolean initialized;
    private boolean started;
    private int transportId = -1;
    private final Map<String, ManagedCall> calls = new ConcurrentHashMap<>();
    private IncomingCallListener incomingCallHandler = (sipCallId, fromUri, type) -> { };
    private BiConsumer<String, CallState> callStateHandler = (sipCallId, state) -> { };
    private volatile boolean muted;
    private volatile boolean videoTransmitEnabled = true;

    public synchronized void init() {
        if (initialized) {
            return;
        }
        try {
            endpoint = new Endpoint();
            endpoint.libCreate();
            endpoint.libInit(new EpConfig());
            initialized = true;
        } catch (Exception exception) {
            throw new SipException("Failed to initialize PJSUA2 endpoint", exception);
        }
    }

    public synchronized void createTransport(int port) {
        ensureInitialized();
        if (transportId >= 0) {
            return;
        }
        try {
            registerCurrentThread();
            TransportConfig config = new TransportConfig();
            try {
                config.setPort(port);
                transportId = endpoint.transportCreate(pjsip_transport_type_e.PJSIP_TRANSPORT_UDP, config);
            } finally {
                config.delete();
            }
        } catch (Exception exception) {
            throw new SipException("Failed to create SIP transport", exception);
        }
    }

    public synchronized void start() {
        ensureInitialized();
        if (started) {
            return;
        }
        try {
            registerCurrentThread();
            endpoint.libStart();
            started = true;
        } catch (Exception exception) {
            throw new SipException("Failed to start PJSUA2 endpoint", exception);
        }
    }

    public synchronized void shutdown() {
        if (endpoint != null && initialized) {
            registerCurrentThread();
        }
        calls.values().forEach(ManagedCall::safeDelete);
        calls.clear();
        if (account != null) {
            account.shutdown();
            account.delete();
            account = null;
        }
        if (endpoint != null) {
            try {
                endpoint.hangupAllCalls();
                endpoint.libDestroy();
            } catch (Exception exception) {
                throw new SipException("Failed to shutdown PJSUA2 endpoint", exception);
            } finally {
                endpoint.delete();
                endpoint = null;
                initialized = false;
                started = false;
                transportId = -1;
            }
        }
    }

    public synchronized void createAccount(SipAccountConfig config) {
        ensureStarted();
        validateConfig(config);
        try {
            registerCurrentThread();
            if (account != null) {
                account.shutdown();
                account.delete();
            }
            SipAccount sipAccount = new SipAccount();
            AccountConfig accountConfig = toAccountConfig(config);
            try {
                sipAccount.create(accountConfig, true);
            } finally {
                accountConfig.delete();
            }
            account = sipAccount;
        } catch (Exception exception) {
            throw new SipException("Failed to create SIP account", exception);
        }
    }

    public synchronized void unregisterAccount() {
        if (account == null) {
            return;
        }
        try {
            registerCurrentThread();
            account.setRegistration(false);
        } catch (Exception exception) {
            throw new SipException("Failed to unregister SIP account", exception);
        }
    }

    public synchronized void refreshRegistration() {
        ensureAccount();
        try {
            registerCurrentThread();
            account.setRegistration(true);
        } catch (Exception exception) {
            throw new SipException("Failed to refresh SIP registration", exception);
        }
    }

    public String makeCall(String sipUri, boolean video) {
        ensureAccount();
        if (sipUri == null || sipUri.isBlank()) {
            throw new IllegalArgumentException("sipUri cannot be blank");
        }
        try {
            registerCurrentThread();
            videoTransmitEnabled = video;
            ManagedCall call = new ManagedCall(account);
            CallOpParam param = new CallOpParam(true);
            try {
                CallSetting setting = new CallSetting();
                try {
                    setting.setAudioCount(1);
                    setting.setVideoCount(video ? 1 : 0);
                    param.setOpt(setting);
                } finally {
                    setting.delete();
                }
                call.makeCall(sipUri.trim(), param);
                String sipCallId = call.sipCallId();
                calls.put(sipCallId, call);
                return sipCallId;
            } finally {
                param.delete();
            }
        } catch (Exception exception) {
            throw new SipException("Failed to make SIP call", exception);
        }
    }

    public void answer(String sipCallId) {
        answer(sipCallId, true);
    }

    public void answer(String sipCallId, boolean video) {
        ManagedCall call = requireCall(sipCallId);
        try {
            registerCurrentThread();
            videoTransmitEnabled = video;
            CallOpParam param = new CallOpParam();
            try {
                param.setStatusCode(pjsip_status_code.PJSIP_SC_OK);
                CallSetting setting = new CallSetting();
                try {
                    setting.setAudioCount(1);
                    setting.setVideoCount(video ? 1 : 0);
                    param.setOpt(setting);
                } finally {
                    setting.delete();
                }
                call.answer(param);
            } finally {
                param.delete();
            }
        } catch (Exception exception) {
            throw new SipException("Failed to answer SIP call " + sipCallId, exception);
        }
    }

    public void hangup(String sipCallId) {
        ManagedCall call = requireCall(sipCallId);
        try {
            registerCurrentThread();
            CallOpParam param = new CallOpParam();
            try {
                param.setStatusCode(pjsip_status_code.PJSIP_SC_DECLINE);
                call.hangup(param);
            } finally {
                param.delete();
            }
        } catch (Exception exception) {
            throw new SipException("Failed to hangup SIP call " + sipCallId, exception);
        }
    }

    public boolean isInitialized() {
        return initialized;
    }

    public void onIncomingCall(BiConsumer<String, String> handler) {
        Objects.requireNonNull(handler, "handler");
        incomingCallHandler = (sipCallId, fromUri, type) -> handler.accept(sipCallId, fromUri);
    }

    public void onIncomingCall(IncomingCallListener handler) {
        incomingCallHandler = Objects.requireNonNull(handler, "handler");
    }

    public void onCallStateChanged(BiConsumer<String, CallState> handler) {
        callStateHandler = Objects.requireNonNull(handler, "handler");
    }

    public void setMuted(String sipCallId, boolean muted) {
        requireCall(sipCallId);
        this.muted = muted;
        applyCaptureMute();
    }

    public void setVideoTransmitEnabled(String sipCallId, boolean enabled) {
        ManagedCall call = requireCall(sipCallId);
        videoTransmitEnabled = enabled;
        try {
            registerCurrentThread();
            CallVidSetStreamParam param = new CallVidSetStreamParam();
            try {
                param.setMedIdx(-1);
                call.vidSetStream(
                        enabled
                                ? pjsua_call_vid_strm_op.PJSUA_CALL_VID_STRM_START_TRANSMIT
                                : pjsua_call_vid_strm_op.PJSUA_CALL_VID_STRM_STOP_TRANSMIT,
                        param
                );
            } finally {
                param.delete();
            }
        } catch (Exception exception) {
            throw new SipException("Failed to change video transmit state for SIP call " + sipCallId, exception);
        }
    }

    private AccountConfig toAccountConfig(SipAccountConfig config) {
        AccountConfig accountConfig = new AccountConfig();
        accountConfig.setIdUri(config.sipUri());
        accountConfig.getRegConfig().setRegistrarUri(config.registrarUri());
        accountConfig.getRegConfig().setRegisterOnAdd(false);
        accountConfig.getVideoConfig().setAutoTransmitOutgoing(true);
        accountConfig.getVideoConfig().setAutoShowIncoming(true);

        AuthCredInfoVector credentials = new AuthCredInfoVector();
        try {
            AuthCredInfo credential = new AuthCredInfo("digest", "*", config.sipUsername(), 0, config.sipPassword());
            try {
                credentials.add(credential);
            } finally {
                credential.delete();
            }
            accountConfig.getSipConfig().setAuthCreds(credentials);
        } finally {
            credentials.delete();
        }

        if (!config.proxyUri().isBlank()) {
            StringVector proxies = new StringVector();
            try {
                proxies.add(config.proxyUri());
                accountConfig.getSipConfig().setProxies(proxies);
            } finally {
                proxies.delete();
            }
        }
        return accountConfig;
    }

    private ManagedCall requireCall(String sipCallId) {
        if (sipCallId == null || sipCallId.isBlank()) {
            throw new IllegalArgumentException("sipCallId cannot be blank");
        }
        ManagedCall call = calls.get(sipCallId);
        if (call == null) {
            throw new IllegalArgumentException("Unknown SIP call id: " + sipCallId);
        }
        return call;
    }

    private void ensureInitialized() {
        if (!initialized || endpoint == null) {
            throw new IllegalStateException("PJSUA2 endpoint is not initialized");
        }
    }

    private void ensureStarted() {
        ensureInitialized();
        if (!started) {
            throw new IllegalStateException("PJSUA2 endpoint is not started");
        }
    }

    private void ensureAccount() {
        ensureStarted();
        if (account == null) {
            throw new IllegalStateException("SIP account is not configured");
        }
    }

    private static void validateConfig(SipAccountConfig config) {
        Objects.requireNonNull(config, "config");
        if (!config.isValid()) {
            throw new IllegalArgumentException("Invalid SIP account config");
        }
    }

    private void connectCallMedia(ManagedCall call) {
        try {
            registerCurrentThread();
            CallInfo info = call.getInfo();
            CallMediaInfoVector media = info.getMedia();
            if (media == null) {
                return;
            }
            for (int index = 0; index < media.size(); index++) {
                CallMediaInfo mediaInfo = media.get(index);
                if (mediaInfo.getStatus() != pjsua_call_media_status.PJSUA_CALL_MEDIA_ACTIVE) {
                    continue;
                }
                if (mediaInfo.getType() == pjmedia_type.PJMEDIA_TYPE_AUDIO) {
                    AudioMedia callAudio = call.getAudioMedia(index);
                    AudioMedia capture = endpoint.audDevManager().getCaptureDevMedia();
                    AudioMedia playback = endpoint.audDevManager().getPlaybackDevMedia();
                    callAudio.startTransmit(playback);
                    capture.startTransmit(callAudio);
                    applyCaptureMute();
                }
            }
        } catch (Exception exception) {
            throw new SipException("Failed to connect SIP call media", exception);
        }
    }

    private void applyCaptureMute() {
        try {
            registerCurrentThread();
            endpoint.audDevManager().getCaptureDevMedia().adjustTxLevel(muted ? 0.0f : 1.0f);
        } catch (Exception exception) {
            throw new SipException("Failed to change microphone level", exception);
        }
    }

    private void registerCurrentThread() {
        if (endpoint == null) {
            return;
        }
        try {
            if (!endpoint.libIsThreadRegistered()) {
                endpoint.libRegisterThread("sipvoip-" + Thread.currentThread().getName());
            }
        } catch (Exception exception) {
            throw new SipException("Failed to register current thread with PJSIP", exception);
        }
    }

    private CallState toCallState(int pjsipState) {
        if (pjsipState == pjsip_inv_state.PJSIP_INV_STATE_CALLING) {
            return CallState.OUTGOING;
        }
        if (pjsipState == pjsip_inv_state.PJSIP_INV_STATE_INCOMING) {
            return CallState.INCOMING;
        }
        if (pjsipState == pjsip_inv_state.PJSIP_INV_STATE_EARLY) {
            return CallState.RINGING;
        }
        if (pjsipState == pjsip_inv_state.PJSIP_INV_STATE_CONNECTING) {
            return CallState.CONNECTING;
        }
        if (pjsipState == pjsip_inv_state.PJSIP_INV_STATE_CONFIRMED) {
            return CallState.ACTIVE;
        }
        if (pjsipState == pjsip_inv_state.PJSIP_INV_STATE_DISCONNECTED) {
            return CallState.ENDED;
        }
        return CallState.IDLE;
    }

    private class SipAccount extends Account {
        @Override
        public void onIncomingCall(OnIncomingCallParam param) {
            ManagedCall call = new ManagedCall(this, param.getCallId());
            String sipCallId = call.sipCallId();
            calls.put(sipCallId, call);
            incomingCallHandler.onIncomingCall(sipCallId, call.remoteUri(), call.hasVideo() ? CallType.VIDEO : CallType.AUDIO);
        }

        @Override
        public void onRegState(OnRegStateParam param) {
            super.onRegState(param);
        }
    }

    private class ManagedCall extends Call {
        ManagedCall(Account account) {
            super(account);
        }

        ManagedCall(Account account, int callId) {
            super(account, callId);
        }

        String sipCallId() {
            try {
                CallInfo info = getInfo();
                String callId = info.getCallIdString();
                if (callId != null && !callId.isBlank()) {
                    return callId;
                }
                return String.valueOf(info.getId());
            } catch (Exception exception) {
                return String.valueOf(getId());
            }
        }

        String remoteUri() {
            try {
                return getInfo().getRemoteUri();
            } catch (Exception exception) {
                return "";
            }
        }

        @Override
        public void onCallState(OnCallStateParam param) {
            String sipCallId = sipCallId();
            CallState state;
            try {
                state = toCallState(getInfo().getState());
            } catch (Exception exception) {
                state = CallState.FAILED;
            }
            callStateHandler.accept(sipCallId, state);
            if (state == CallState.ENDED || state == CallState.FAILED || state == CallState.REJECTED) {
                calls.remove(sipCallId);
            }
        }

        @Override
        public void onCallMediaState(OnCallMediaStateParam param) {
            connectCallMedia(this);
            if (!videoTransmitEnabled) {
                setVideoTransmitEnabled(sipCallId(), false);
            }
        }

        boolean hasVideo() {
            try {
                CallMediaInfoVector media = getInfo().getMedia();
                if (media == null) {
                    return false;
                }
                for (int index = 0; index < media.size(); index++) {
                    if (media.get(index).getType() == pjmedia_type.PJMEDIA_TYPE_VIDEO) {
                        return true;
                    }
                }
            } catch (Exception ignored) {
            }
            return false;
        }

        void safeDelete() {
            try {
                delete();
            } catch (RuntimeException ignored) {
            }
        }
    }

    @FunctionalInterface
    public interface IncomingCallListener {
        void onIncomingCall(String sipCallId, String fromUri, CallType type);
    }
}
