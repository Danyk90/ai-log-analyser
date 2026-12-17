package com.epam.loganalyser.server.live;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Optional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(LiveUpdateController.class)
class LiveUpdateControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private LiveUpdateBroadcaster broadcaster;

    @Test
    void respondsWithServiceUnavailableAndRetryAfterWhenThereIsNoRoomForAnotherStream() throws Exception {
        when(broadcaster.subscribe()).thenReturn(Optional.empty());

        mockMvc.perform(get("/live/errors").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isServiceUnavailable())
                .andExpect(header().string("Retry-After", "10"));
    }

    @Test
    void startsAnEventStreamWithoutProxyBuffering() throws Exception {
        // Completed up front so the async response can finish; the content type is only known once it does
        SseEmitter emitter = new SseEmitter();
        emitter.complete();
        when(broadcaster.subscribe()).thenReturn(Optional.of(emitter));

        MvcResult started = mockMvc.perform(get("/live/errors").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andExpect(status().isOk())
                .andExpect(header().string("X-Accel-Buffering", "no"))
                .andExpect(header().string("Cache-Control", "no-cache"))
                .andReturn();

        mockMvc.perform(asyncDispatch(started))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM));
    }
}
