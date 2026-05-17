package edu.pswk.ricart.shared;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Global exception handler producing consistent JSON error responses for all
 * REST controllers.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * Handles generic exceptions that were not processed by more specific
     * handlers.
     *
     * @param ex thrown exception
     * @return error response
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleException(final Exception ex) {
        LOGGER.error("Unhandled exception", ex);
        final String requestId = UUID.randomUUID().toString();
        final Map<String, Object> body = Map.of(
                "error", ex.getClass().getSimpleName(),
                "message", ex.getMessage(),
                "timestamp", Instant.now()
        );
        final ApiResponse<Map<String, Object>> response = ApiResponse.of(body, requestId);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
    }

    /**
     * Handles validation errors thrown by Spring when request payloads fail
     * to satisfy declared constraints.
     *
     * @param ex validation exception
     * @return error response
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Map<String, Object>>> handleValidationException(
            final MethodArgumentNotValidException ex
    ) {
        final String requestId = UUID.randomUUID().toString();
        final Map<String, Object> body = Map.of(
                "error", "ValidationError",
                "message", ex.getMessage(),
                "timestamp", Instant.now()
        );
        final ApiResponse<Map<String, Object>> response = ApiResponse.of(body, requestId);
        return ResponseEntity.badRequest().body(response);
    }
}

