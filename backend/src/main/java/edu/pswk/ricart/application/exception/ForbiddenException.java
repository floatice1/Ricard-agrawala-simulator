package edu.pswk.ricart.application.exception;

/** Thrown when an authenticated user is not permitted to perform an action. Maps to 403. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(final String message) {
        super(message);
    }
}
