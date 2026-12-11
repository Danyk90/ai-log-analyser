package com.epam.loganalyser.server.web.api;

import com.epam.loganalyser.server.ingest.ErrorIngestionService;
import com.epam.loganalyser.server.ingest.IngestResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ErrorEventController.class)
class ErrorEventControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ErrorIngestionService ingestionService;

    @Test
    void acceptsCapturedError() throws Exception {
        when(ingestionService.ingest(any())).thenReturn(new IngestResult("0123456789abcdef", true));

        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"appName":"order-service","occurredAt":"2026-12-11T10:15:30Z","level":"ERROR",
                                 "message":"Checkout failed","exceptionClass":"java.lang.NullPointerException",
                                 "stackTrace":"java.lang.NullPointerException\\n\\tat a.B.c(B.java:1)"}
                                """))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.fingerprint").value("0123456789abcdef"))
                .andExpect(jsonPath("$.newGroup").value(true));
    }

    @Test
    void rejectsEventWithoutStackTrace() throws Exception {
        mockMvc.perform(post("/api/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"appName":"order-service","exceptionClass":"java.lang.NullPointerException"}
                                """))
                .andExpect(status().isBadRequest());

        verify(ingestionService, never()).ingest(any());
    }
}
