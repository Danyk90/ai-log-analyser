package com.epam.loganalyser.server.web.api;

import com.epam.loganalyser.server.ai.InsightException;
import com.epam.loganalyser.server.domain.ErrorGroupNotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps exceptions from the REST API to RFC 9457 problem responses.
 */
@RestControllerAdvice(basePackageClasses = ApiExceptionHandler.class)
public class ApiExceptionHandler {

    /** The AI model could not be reached or gave an unusable reply. */
    @ExceptionHandler(InsightException.class)
    ProblemDetail handleInsightFailure(InsightException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY, e.getMessage());
    }

    @ExceptionHandler(ErrorGroupNotFoundException.class)
    ProblemDetail handleGroupNotFound(ErrorGroupNotFoundException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }
}
