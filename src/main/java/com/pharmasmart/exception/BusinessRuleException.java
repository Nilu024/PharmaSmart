package com.pharmasmart.exception;

/**
 * Thrown when a request is well-formed but violates a business rule
 * (for example selling an expired batch or billing a restricted drug without a prescription).
 */
public class BusinessRuleException extends RuntimeException {

    public BusinessRuleException(String message) {
        super(message);
    }
}
