package edu.pswk.ricart.application.exception;

/** Thrown when a resource already exists and cannot be duplicated. Maps to 409. */
public class ConflictException extends RuntimeException {
    public ConflictException(final String message) {
        super(message);
    }
}
