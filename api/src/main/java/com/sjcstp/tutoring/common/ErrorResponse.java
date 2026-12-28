package com.sjcstp.tutoring.common;

import org.springframework.http.HttpStatusCode;

public record ErrorResponse(int status, String code, String message) {
    public static ErrorResponse of(HttpStatusCode status, String code, String message) {
        return new ErrorResponse(status.value(), code, message);
    }
}
