package edu.pswk.ricart.application.exception;

/** Thrown when authentication fails (wrong credentials, expired/invalid token). Maps to 401. */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(final String message) {
        super(message);
    }
}
