package com.apiforge.service;

public final class ApiKeyRateLimitPolicyActivationException extends RuntimeException {

    private final String errorCode;
    private final boolean retryable;

    public ApiKeyRateLimitPolicyActivationException(
            String errorCode, boolean retryable, Throwable cause) {
        super(errorCode, cause);
        this.errorCode = errorCode;
        this.retryable = retryable;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public boolean isRetryable() {
        return retryable;
    }
}
