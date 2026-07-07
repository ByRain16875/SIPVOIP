package org.pc.sip;

import java.util.Locale;
import java.util.Objects;

public class SipAccountConfig {
    private final String sipUsername;
    private final String sipDomain;
    private final String sipPassword;
    private final String proxyHost;
    private final int proxyPort;
    private final String transport;

    public SipAccountConfig(String sipUsername, String sipDomain, String sipPassword) {
        this(sipUsername, sipDomain, sipPassword, sipDomain, 5060, "UDP");
    }

    public SipAccountConfig(
            String sipUsername,
            String sipDomain,
            String sipPassword,
            String proxyHost,
            int proxyPort,
            String transport
    ) {
        this.sipUsername = normalizeRequired(sipUsername, "sipUsername");
        this.sipDomain = normalizeRequired(sipDomain, "sipDomain");
        this.sipPassword = Objects.requireNonNullElse(sipPassword, "");
        this.proxyHost = normalizeOptional(proxyHost);
        this.proxyPort = proxyPort;
        this.transport = normalizeTransport(transport);
    }

    public String sipUsername() {
        return sipUsername;
    }

    public String sipDomain() {
        return sipDomain;
    }

    public String sipPassword() {
        return sipPassword;
    }

    public String proxyHost() {
        return proxyHost;
    }

    public int proxyPort() {
        return proxyPort;
    }

    public String transport() {
        return transport;
    }

    public String sipUri() {
        return "sip:" + sipUsername + "@" + sipDomain;
    }

    public String registrarUri() {
        return "sip:" + sipDomain;
    }

    public String proxyUri() {
        if (proxyHost == null || proxyHost.isBlank()) {
            return "";
        }
        String transportParam = transport == null || transport.isBlank()
                ? ""
                : ";transport=" + transport.toLowerCase(Locale.ROOT);
        return "sip:" + proxyHost + ":" + proxyPort + transportParam;
    }

    public boolean isValid() {
        return !sipUsername.isBlank()
                && !sipDomain.isBlank()
                && !sipPassword.isBlank()
                && (proxyHost == null || !proxyHost.isBlank())
                && proxyPort > 0
                && proxyPort <= 65535
                && isSupportedTransport(transport);
    }

    private static String normalizeRequired(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value.trim();
    }

    private static String normalizeOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static String normalizeTransport(String value) {
        if (value == null || value.isBlank()) {
            return "UDP";
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isSupportedTransport(String value) {
        return "UDP".equals(value) || "TCP".equals(value) || "TLS".equals(value);
    }
}
