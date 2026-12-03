package com.safeai.wallet.error;

import org.springframework.http.HttpStatus;

/**
 * Base class for errors that map to a specific HTTP status and a stable, machine-readable code.
 * Throwing one inside a transaction rolls that transaction back.
 */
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

    public static ApiException badRequest(String message) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", message);
    }

    public static ApiException accountNotFound(long accountId) {
        return new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND",
                "Account " + accountId + " does not exist");
    }

    public static ApiException idempotencyKeyReused(String key) {
        return new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "IDEMPOTENCY_KEY_REUSED",
                "Idempotency-Key '" + key + "' was already used for a different request");
    }
}
