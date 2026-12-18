package com.pharmasmart.exception;

/** Thrown when a requested record does not exist. Rendered as the 404 page. */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
