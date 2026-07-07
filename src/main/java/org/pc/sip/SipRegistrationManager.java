package org.pc.sip;

import java.util.Objects;

public class SipRegistrationManager {
    private final SipClient sipClient;
    private SipAccountConfig currentConfig;
    private boolean registered;

    public SipRegistrationManager(SipClient sipClient) {
        this.sipClient = Objects.requireNonNull(sipClient, "sipClient");
    }

    public void register(SipAccountConfig config) {
        if (config == null || !config.isValid()) {
            throw new IllegalArgumentException("Invalid SIP account config");
        }
        if (!sipClient.isStarted()) {
            sipClient.start();
        }
        sipClient.configure(config);
        sipClient.register();
        currentConfig = config;
        registered = true;
    }

    public void refreshRegistration() {
        ensureRegisteredConfig();
        sipClient.register();
        registered = true;
    }

    public void unregister() {
        if (!registered && currentConfig == null) {
            return;
        }
        sipClient.unregister();
        registered = false;
    }

    public boolean isRegistered() {
        return registered;
    }

    public SipAccountConfig currentConfig() {
        return currentConfig;
    }

    private void ensureRegisteredConfig() {
        if (currentConfig == null) {
            throw new IllegalStateException("No SIP account has been registered");
        }
    }
}
