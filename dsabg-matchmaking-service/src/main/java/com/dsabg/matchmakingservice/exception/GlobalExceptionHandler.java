package com.dsabg.matchmakingservice.exception;

import feign.FeignException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> handleIllegalArgument(IllegalArgumentException exception) {
        String message = exception.getMessage() != null
                ? exception.getMessage()
                : "Invalid matchmaking request";
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "error", "INVALID_REQUEST",
                        "message", message
                ));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> handleIllegalState(IllegalStateException exception) {
        String message = exception.getMessage() != null
                ? exception.getMessage()
                : "Matchmaking request conflicts with current queue state";

        boolean upstreamOrSerializationError = message.startsWith("Failed to ")
                || message.startsWith("Battle service returned");

        HttpStatus status = upstreamOrSerializationError
                ? HttpStatus.BAD_GATEWAY
                : HttpStatus.CONFLICT;

        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "error", upstreamOrSerializationError ? "MATCHMAKING_ERROR" : "MATCHMAKING_CONFLICT",
                        "message", message
                ));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableBody(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest()
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "error", "INVALID_REQUEST_BODY",
                        "message", "The request body contains invalid JSON or unsupported values."
                ));
    }

    @ExceptionHandler(FeignException.class)
    public ResponseEntity<Map<String, String>> handleFeignException(FeignException exception) {
        HttpStatus status = exception.status() == 503 || exception.status() <= 0
                ? HttpStatus.SERVICE_UNAVAILABLE
                : HttpStatus.BAD_GATEWAY;

        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "error", "UPSTREAM_SERVICE_ERROR",
                        "message", "Profile or Battle service is currently unavailable. Please try again."
                ));
    }
}
