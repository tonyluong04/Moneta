package com.networthtracker.backend.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.databind.exc.InvalidFormatException;

import java.util.Map;
import java.util.StringJoiner;

// turns exceptions from any controller into the {"error": "..."} shape the frontend reads.
// without this, a @Valid failure escapes to /error, gets blocked by spring security,
// and the browser only sees an empty 403.
@RestControllerAdvice
public class GlobalExceptionHandler {

    // @Valid failures — report the first field message,
    // e.g. "Password must be at least 8 characters"
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidationError(
            MethodArgumentNotValidException ex) {
        String message = "Invalid request";

        FieldError firstFieldError = ex.getBindingResult().getFieldError();
        if (firstFieldError != null && firstFieldError.getDefaultMessage() != null) {
            message = firstFieldError.getDefaultMessage();
        }

        return ResponseEntity.badRequest().body(Map.of("error", message));
    }

    /**
     * A body jackson could not parse at all, so @Valid never got to run. The common
     * case is an unknown enum name — a category of "SAVINGS" rather than "CASH" —
     * which otherwise surfaces as spring's default error body and reaches the
     * frontend as a bare "Request failed".
     *
     * InvalidFormatException comes from tools.jackson, not com.fasterxml.jackson:
     * spring boot 4 ships jackson 3. The old 2.x package is still on the classpath
     * (java-jwt pulls it in), so importing the wrong one compiles happily and then
     * never matches at runtime.
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableBody(
            HttpMessageNotReadableException ex) {
        String message = "Request body could not be read";

        if (ex.getCause() instanceof InvalidFormatException cause) {
            Class<?> targetType = cause.getTargetType();
            if (targetType != null && targetType.isEnum()) {
                message = "\"" + cause.getValue() + "\" is not a valid "
                        + targetType.getSimpleName() + " value";
            } else {
                message = "Invalid value: " + cause.getValue();
            }
        }

        return ResponseEntity.badRequest().body(Map.of("error", message));
    }

    /**
     * A query parameter spring could not bind — the common case is an unknown enum
     * name, ?priceSource=FOO. Spring's own resolver already answers 400, but its body
     * goes out as /error's generic JSON with no "error" field, so the frontend reads
     * it as a bare "Request failed" — the same dead end the body handler above fixes.
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleUnbindableParameter(
            MethodArgumentTypeMismatchException ex) {
        Class<?> requiredType = ex.getRequiredType();
        String message = "Invalid value for " + ex.getName() + ": " + ex.getValue();

        if (requiredType != null && requiredType.isEnum()) {
            message = ex.getName() + " must be one of: " + allowed(requiredType);
        }

        return ResponseEntity.badRequest().body(Map.of("error", message));
    }

    // every constant of an enum, for a message that says what would have worked
    private static String allowed(Class<?> enumType) {
        StringJoiner values = new StringJoiner(", ");
        for (Object constant : enumType.getEnumConstants()) {
            values.add(constant.toString());
        }
        return values.toString();
    }

    // the one place a service's IllegalArgumentException becomes a 400 — no controller has its own handler
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleBadRequest(IllegalArgumentException ex) {
        String message = ex.getMessage() != null ? ex.getMessage() : "Invalid request";
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }
}
