package com.restaurant.backend.service;

/**
 * Thrown when a requested record does not exist. Mapped to HTTP 404 by
 * ApiExceptionHandler.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
