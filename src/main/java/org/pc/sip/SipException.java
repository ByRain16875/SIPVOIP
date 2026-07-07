package org.pc.sip;

public class SipException extends RuntimeException {
    public SipException(String message) {
        super(message);
    }

    public SipException(String message, Throwable cause) {
        super(message, cause);
    }
}
