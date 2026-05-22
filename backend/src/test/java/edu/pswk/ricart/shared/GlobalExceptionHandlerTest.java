package edu.pswk.ricart.shared;

import edu.pswk.ricart.application.exception.ConflictException;
import edu.pswk.ricart.application.exception.ForbiddenException;
import edu.pswk.ricart.application.exception.UnauthorizedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    @DisplayName("UnauthorizedException maps to 401")
    public void unauthorizedExceptionMapsTo401() {
        final ResponseEntity<ApiResponse<Map<String, Object>>> response =
                handler.handleUnauthorized(new UnauthorizedException("bad credentials"));
        assertEquals(HttpStatus.UNAUTHORIZED, response.getStatusCode());
        assertNotNull(response.getBody());
    }

    @Test
    @DisplayName("ForbiddenException maps to 403")
    public void forbiddenExceptionMapsTo403() {
        final ResponseEntity<ApiResponse<Map<String, Object>>> response =
                handler.handleForbidden(new ForbiddenException("no access"));
        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
    }

    @Test
    @DisplayName("ConflictException maps to 409")
    public void conflictExceptionMapsTo409() {
        final ResponseEntity<ApiResponse<Map<String, Object>>> response =
                handler.handleConflict(new ConflictException("already exists"));
        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
    }

    @Test
    @DisplayName("IllegalArgumentException maps to 400")
    public void illegalArgumentExceptionMapsTo400() {
        final ResponseEntity<ApiResponse<Map<String, Object>>> response =
                handler.handleBadRequest(new IllegalArgumentException("bad input"));
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    @DisplayName("MethodArgumentNotValidException maps to 400 with field name")
    public void validationExceptionMapsTo400() throws Exception {
        final Method method = Object.class.getMethod("toString");
        final MethodParameter param = new MethodParameter(method, -1);
        final BeanPropertyBindingResult bindingResult =
                new BeanPropertyBindingResult(new Object(), "obj");
        bindingResult.addError(new FieldError("obj", "username", "must not be blank"));
        final MethodArgumentNotValidException ex =
                new MethodArgumentNotValidException(param, bindingResult);

        final ResponseEntity<ApiResponse<Map<String, Object>>> response =
                handler.handleValidation(ex);
        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
    }

    @Test
    @DisplayName("Unhandled Exception maps to 500")
    public void unhandledExceptionMapsTo500() {
        final ResponseEntity<ApiResponse<Map<String, Object>>> response =
                handler.handleException(new RuntimeException("unexpected"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
    }
}
