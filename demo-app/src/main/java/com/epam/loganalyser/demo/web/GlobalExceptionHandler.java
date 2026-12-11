package com.epam.loganalyser.demo.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.UUID;

/**
 * Logs unhandled exceptions at ERROR, which is what log-insight-lib captures, and returns a short 500.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(Exception.class)
    public ProblemDetail handle(Exception e, HttpServletRequest request) {
        String correlationId = UUID.randomUUID().toString();
        try (var ignored = MDC.putCloseable("correlationId", correlationId);
             var ignoredUser = MDC.putCloseable("userId", "demo-user")) {
            log.error("Request {} {} failed", request.getMethod(), request.getRequestURI(), e);
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong. The error has been sent to AI Log Insight.");
        problem.setProperty("correlationId", correlationId);
        return problem;
    }
}
