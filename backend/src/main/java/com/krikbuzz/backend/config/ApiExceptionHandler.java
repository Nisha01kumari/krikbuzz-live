package com.krikbuzz.backend.config;

import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/** Turns errors into small, clear JSON bodies like {"error": "..."} that the frontend can show. */
@RestControllerAdvice
public class ApiExceptionHandler {

    // For errors we throw ourselves, like 409 "Email already registered" and 401 "Invalid email or password".
    // Some of them carry headers too (for example 429 with Retry-After), so we pass those on.
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleStatus(ResponseStatusException ex) {
        String message = ex.getReason() == null ? "error" : ex.getReason();
        return ResponseEntity.status(ex.getStatusCode()).headers(ex.getHeaders())
                .body(Map.<String, Object>of("error", message));
    }

    // For bad input (@Valid failed): 400 plus which field is wrong and why.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> fields.putIfAbsent(e.getField(), String.valueOf(e.getDefaultMessage())));
        return ResponseEntity.badRequest()
                .body(Map.<String, Object>of("error", "validation_failed", "fields", fields));
    }
}