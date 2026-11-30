package com.apiforge.service;

public class ApiKeyRateLimitStorageException extends RuntimeException {

    public ApiKeyRateLimitStorageException(String message) {
        super(message);
    }

    public ApiKeyRateLimitStorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
