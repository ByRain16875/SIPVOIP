package org.pc.websocket;

import java.time.Duration;
import java.util.Objects;

public class ReconnectPolicy {
    private final int maxAttempts;
    private final Duration initialDelay;
    private final Duration maxDelay;
    private int currentAttempts;

    public ReconnectPolicy() {
        this(5, Duration.ofSeconds(1), Duration.ofSeconds(30));
    }

    public ReconnectPolicy(int maxAttempts, Duration initialDelay, Duration maxDelay) {
        if (maxAttempts == 0 || maxAttempts < -1) {
            throw new IllegalArgumentException("maxAttempts must be positive or -1 for unlimited retries");
        }
        this.maxAttempts = maxAttempts;
        this.initialDelay = requirePositive(initialDelay, "initialDelay");
        this.maxDelay = requirePositive(maxDelay, "maxDelay");
        if (this.maxDelay.compareTo(this.initialDelay) < 0) {
            throw new IllegalArgumentException("maxDelay cannot be less than initialDelay");
        }
    }

    public synchronized boolean canRetry() {
        return maxAttempts < 0 || currentAttempts < maxAttempts;
    }

    public synchronized Duration nextDelay() {
        int exponent = Math.max(0, currentAttempts - 1);
        long multiplier = exponent >= Long.SIZE - 1 ? Long.MAX_VALUE : 1L << exponent;
        long delayMillis = saturatingMultiply(initialDelay.toMillis(), multiplier);
        return Duration.ofMillis(Math.min(delayMillis, maxDelay.toMillis()));
    }

    public synchronized void reset() {
        currentAttempts = 0;
    }

    public synchronized void recordFailure() {
        if (currentAttempts < Integer.MAX_VALUE) {
            currentAttempts++;
        }
    }

    public int maxAttempts() {
        return maxAttempts;
    }

    public Duration initialDelay() {
        return initialDelay;
    }

    public Duration maxDelay() {
        return maxDelay;
    }

    public synchronized int currentAttempts() {
        return currentAttempts;
    }

    private static Duration requirePositive(Duration value, String name) {
        Objects.requireNonNull(value, name);
        if (value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(name + " must be positive");
        }
        return value;
    }

    private static long saturatingMultiply(long left, long right) {
        if (left <= 0 || right <= 0) {
            return 0;
        }
        if (left > Long.MAX_VALUE / right) {
            return Long.MAX_VALUE;
        }
        return left * right;
    }
}
