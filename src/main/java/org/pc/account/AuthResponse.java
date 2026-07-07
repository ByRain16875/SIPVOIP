package org.pc.account;

public record AuthResponse(boolean success, String message, long userId) {
    public static AuthResponse failure(String message) {
        return new AuthResponse(false, message, 0L);
    }
}
