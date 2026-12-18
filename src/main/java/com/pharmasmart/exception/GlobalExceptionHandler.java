package com.pharmasmart.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

/**
 * Maps application exceptions to the Thymeleaf error pages. Anything not handled here
 * falls through to Spring Boot's error handling, which also renders templates/error/*.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    public ModelAndView handleNotFound(ResourceNotFoundException ex) {
        log.debug("Resource not found: {}", ex.getMessage());
        return errorView(HttpStatus.NOT_FOUND, "error/404", ex.getMessage());
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ModelAndView handleBusinessRule(BusinessRuleException ex) {
        log.debug("Business rule violation: {}", ex.getMessage());
        return errorView(HttpStatus.UNPROCESSABLE_ENTITY, "error/error", ex.getMessage());
    }

    private static ModelAndView errorView(HttpStatus status, String view, String detail) {
        ModelAndView mav = new ModelAndView(view);
        mav.setStatus(status);
        mav.addObject("status", status.value());
        mav.addObject("detail", detail);
        return mav;
    }
}
