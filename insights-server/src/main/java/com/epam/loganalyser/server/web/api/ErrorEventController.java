package com.epam.loganalyser.server.web.api;

import com.epam.loganalyser.server.ingest.ErrorEventRequest;
import com.epam.loganalyser.server.ingest.ErrorIngestionService;
import com.epam.loganalyser.server.ingest.IngestResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/events")
public class ErrorEventController {

    private final ErrorIngestionService ingestionService;

    public ErrorEventController(ErrorIngestionService ingestionService) {
        this.ingestionService = ingestionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    public IngestResult receive(@Valid @RequestBody ErrorEventRequest request) {
        return ingestionService.ingest(request);
    }
}
