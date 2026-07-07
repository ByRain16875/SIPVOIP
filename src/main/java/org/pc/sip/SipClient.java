package org.pc.sip;

import java.util.Objects;

public class SipClient {
    private static final int DEFAULT_SIP_PORT = Integer.getInteger("sipvoip.sip.localPort", 0);

    private final Pjsua2Endpoint endpoint;
    private SipAccountConfig accountConfig;
    private boolean started;

    public SipClient() {
        this(new Pjsua2Endpoint());
    }

    public SipClient(Pjsua2Endpoint endpoint) {
        this.endpoint = Objects.requireNonNull(endpoint, "endpoint");
    }

    public synchronized void start() {
        if (started) {
            return;
        }
        endpoint.init();
        endpoint.createTransport(DEFAULT_SIP_PORT);
        endpoint.start();
        started = true;
    }

    public synchronized void stop() {
        if (!started) {
            return;
        }
        endpoint.shutdown();
        started = false;
    }

    public synchronized void configure(SipAccountConfig config) {
        requireStarted();
        if (config == null || !config.isValid()) {
            throw new IllegalArgumentException("Invalid SIP account config");
        }
        accountConfig = config;
        endpoint.createAccount(config);
    }

    public synchronized void register() {
        requireStarted();
        if (accountConfig == null) {
            throw new IllegalStateException("SIP account is not configured");
        }
        endpoint.refreshRegistration();
    }

    public synchronized void unregister() {
        requireStarted();
        endpoint.unregisterAccount();
    }

    public String makeCall(String targetSipUri, boolean video) {
        requireStarted();
        return endpoint.makeCall(targetSipUri, video);
    }

    public void answerCall(String sipCallId) {
        requireStarted();
        endpoint.answer(sipCallId);
    }

    public void answerCall(String sipCallId, boolean video) {
        requireStarted();
        endpoint.answer(sipCallId, video);
    }

    public void hangupCall(String sipCallId) {
        requireStarted();
        endpoint.hangup(sipCallId);
    }

    public void setMuted(String sipCallId, boolean muted) {
        requireStarted();
        endpoint.setMuted(sipCallId, muted);
    }

    public void setVideoTransmitEnabled(String sipCallId, boolean enabled) {
        requireStarted();
        endpoint.setVideoTransmitEnabled(sipCallId, enabled);
    }

    public boolean isStarted() {
        return started;
    }

    public SipAccountConfig accountConfig() {
        return accountConfig;
    }

    public Pjsua2Endpoint endpoint() {
        return endpoint;
    }

    private void requireStarted() {
        if (!started) {
            throw new IllegalStateException("SIP client is not started");
        }
    }
}
