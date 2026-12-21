package com.powerbank.shared;

import com.powerbank.exception.ApiException;
import org.springframework.http.HttpStatus;

/** One way to build the conflict the API returns when a request cannot be honoured. */
public final class Errors {

    private Errors() { }

    public static ApiException conflict(String code, String message) {
        return new ApiException(HttpStatus.CONFLICT, code, message);
    }
}
