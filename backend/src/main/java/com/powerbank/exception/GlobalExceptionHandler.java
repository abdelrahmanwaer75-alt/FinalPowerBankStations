package com.powerbank.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.LinkedHashMap;
import java.util.Map;
import com.powerbank.feature.station.data.PowerBank;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ResponseEntity<Map<String, Object>> handleApi(ApiException ex) {
        return body(ex.getStatus(), ex.getCode(), ex.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fields = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors().forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Some fields are invalid", fields);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, Object>> handleConflict(DataIntegrityViolationException ex) {
        // The exact database message goes to the server console so the real cause is visible.
        String cause = ex.getMostSpecificCause().getMessage();
        System.err.println("[DATA INTEGRITY] " + cause);
        String detail = cause == null ? "" : cause.toLowerCase(java.util.Locale.ROOT);
        if (detail.contains("uq_rentals_active_user")) {
            // An operational problem, not something a customer can act on: log it
            // for the team and give the customer a plain retry message.
            System.err.println("[SCHEMA] uq_rentals_active_user still exists; the latest migration has not been applied");
            return body(HttpStatus.CONFLICT, "RENTAL_NOT_ALLOWED",
                    "This rental could not be started. Please refresh and try again.", null);
        }
        if (detail.contains("uq_rentals_active_powerbank") || detail.contains("uq_reservations_open_powerbank")) {
            return body(HttpStatus.CONFLICT, "POWERBANK_JUST_TAKEN",
                    "This PowerBank was just reserved by someone else. Refresh the station and choose another available unit.", null);
        }
        if (detail.contains("uq_rentals_reservation")) {
            return body(HttpStatus.CONFLICT, "RESERVATION_ALREADY_USED",
                    "This reservation has already been used or is no longer active. Refresh My PowerBanks and try again.", null);
        }
        return body(HttpStatus.CONFLICT, "DATA_CONFLICT",
                "This change conflicts with the current reservation or PowerBank status. Refresh the page and try again.", null);
    }

    /** A malformed or missing part of the request is the caller's problem, not a server fault. */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    ResponseEntity<Map<String, Object>> handleBadRequest(Exception ex) {
        return body(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "The request could not be read. Check the values you sent.", null);
    }

    /** The wrong content type is a 415, not a server fault: a multipart form posted as JSON. */
    @ExceptionHandler(org.springframework.web.HttpMediaTypeNotSupportedException.class)
    ResponseEntity<Map<String, Object>> handleMediaType(Exception ex) {
        return body(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "This action expects a different kind of request.", null);
    }

    /** A multipart request that arrived broken or without its parts. */
    @ExceptionHandler(org.springframework.web.multipart.MultipartException.class)
    ResponseEntity<Map<String, Object>> handleMultipart(Exception ex) {
        return body(HttpStatus.BAD_REQUEST, "BAD_REQUEST", "The request could not be read. Check the values you sent.", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<Map<String, Object>> handleMethod(HttpRequestMethodNotSupportedException ex) {
        return body(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "This action does not accept that method.", null);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<Map<String, Object>> handleMissingPath(NoResourceFoundException ex) {
        return body(HttpStatus.NOT_FOUND, "NOT_FOUND", "There is nothing at this address.", null);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<Map<String, Object>> handleOther(Exception ex) {
        // Details go to the server log only, never to the client.
        ex.printStackTrace();
        return body(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "Something went wrong on the server", null);
    }

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String code, String message, Object fields) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("code", code);
        map.put("message", message);
        if (fields != null) map.put("fields", fields);
        return ResponseEntity.status(status).body(map);
    }
}
