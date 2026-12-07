package com.revio.common.error;

import org.springframework.http.HttpStatus;

/** Any expected business/HTTP error. Thrown anywhere, rendered once by GlobalExceptionHandler. */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public ApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public static ApiException badRequest(String msg) {
        return new ApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", msg);
    }

    public static ApiException unauthorized(String msg) {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", msg);
    }

    public static ApiException forbidden(String msg) {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", msg);
    }

    public static ApiException notFound(String msg) {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", msg);
    }

    public static ApiException conflict(String msg) {
        return new ApiException(HttpStatus.CONFLICT, "CONFLICT", msg);
    }

    /** Request is well-formed but violates a business rule (e.g. coverage policy). */
    public static ApiException unprocessable(String code, String msg) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, code, msg);
    }

    public static ApiException tooManyRequests(String msg) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", msg);
    }

    public static ApiException badGateway(String msg) {
        return new ApiException(HttpStatus.BAD_GATEWAY, "BAD_GATEWAY", msg);
    }

    public static ApiException unavailable(String msg) {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", msg);
    }
}
