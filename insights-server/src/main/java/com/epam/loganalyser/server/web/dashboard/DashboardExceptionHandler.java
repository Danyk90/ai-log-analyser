package com.epam.loganalyser.server.web.dashboard;

import com.epam.loganalyser.server.domain.ErrorGroupNotFoundException;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.io.IOException;

/**
 * Maps exceptions from the dashboard pages to error pages.
 */
@ControllerAdvice(assignableTypes = DashboardController.class)
public class DashboardExceptionHandler {

    /** Renders the standard 404 error page. */
    @ExceptionHandler(ErrorGroupNotFoundException.class)
    void handleGroupNotFound(ErrorGroupNotFoundException e, HttpServletResponse response) throws IOException {
        response.sendError(HttpServletResponse.SC_NOT_FOUND, e.getMessage());
    }
}
