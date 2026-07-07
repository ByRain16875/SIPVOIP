package org.pc.session;

import java.time.Instant;
import java.util.Objects;
import org.pc.sip.SipAccountConfig;

public class UserSession {
    private final long userId;
    private final String username;
    private final String displayName;
    private final String token;
    private final SipAccountConfig sipAccountConfig;
    private final Instant loginAt;

    public UserSession(
            long userId,
            String username,
            String displayName,
            String token,
            SipAccountConfig sipAccountConfig,
            Instant loginAt
    ) {
        this.userId = userId;
        this.username = requireText(username, "username");
        this.displayName = normalizeDisplayName(displayName, username);
        this.token = token == null ? "" : token;
        this.sipAccountConfig = sipAccountConfig;
        this.loginAt = Objects.requireNonNull(loginAt, "loginAt");
    }

    public UserSession(
            long userId,
            String username,
            String displayName,
            String token,
            SipAccountConfig sipAccountConfig
    ) {
        this(userId, username, displayName, token, sipAccountConfig, Instant.now());
    }

    public long userId() {
        return userId;
    }

    public String username() {
        return username;
    }

    public String displayName() {
        return displayName;
    }

    public String token() {
        return token;
    }

    public SipAccountConfig sipAccountConfig() {
        return sipAccountConfig;
    }

    public Instant loginAt() {
        return loginAt;
    }

    public boolean hasSipConfigured() {
        return sipAccountConfig != null;
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " cannot be blank");
        }
        return value;
    }

    private static String normalizeDisplayName(String displayName, String username) {
        if (displayName == null || displayName.isBlank()) {
            return username;
        }
        return displayName;
    }
}
