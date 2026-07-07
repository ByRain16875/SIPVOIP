package org.server.account;

public record AuthResult(boolean success, String message, long userId) {
    public static AuthResult success(String message) {
        return success(message, 0L);
    }

    public static AuthResult success(String message, long userId) {
        return new AuthResult(true, message, userId);
    }

    public static AuthResult failure(String message) {
        return new AuthResult(false, message, 0L);
    }
}
