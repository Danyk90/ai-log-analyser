package com.epam.loganalyser.demo.web;

import com.epam.loganalyser.demo.shop.AccountService;
import com.epam.loganalyser.demo.shop.CheckoutService;
import com.epam.loganalyser.demo.shop.PaymentService;
import com.epam.loganalyser.demo.shop.ShippingClient;
import com.epam.loganalyser.demo.shop.StockAllocator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(BugController.class)
@Import({CheckoutService.class, StockAllocator.class, PaymentService.class, ShippingClient.class,
        AccountService.class})
@ExtendWith(OutputCaptureExtension.class)
class BugControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @ParameterizedTest
    @CsvSource({
            "/bugs/npe, java.lang.NullPointerException",
            "/bugs/index, java.lang.ArrayIndexOutOfBoundsException",
            "/bugs/illegal-state, java.lang.IllegalStateException",
            "/bugs/timeout, java.net.SocketTimeoutException",
            "/bugs/leaky, java.lang.IllegalArgumentException"
    })
    void bugEndpointReturns500AndLogsTheException(String path, String exceptionClass, CapturedOutput output)
            throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.correlationId").isNotEmpty());

        assertThat(output.getOut())
                .contains("ERROR")
                .contains("Request GET " + path + " failed")
                .contains(exceptionClass);
    }

    @Test
    void leakyBugLogsSensitiveValuesAndAnInjectionAttemptForTheGuardrailDemo(CapturedOutput output)
            throws Exception {
        mockMvc.perform(get("/bugs/leaky")).andExpect(status().isInternalServerError());

        assertThat(output.getOut())
                .contains(AccountService.DEMO_EMAIL)
                .contains("password=" + AccountService.DEMO_PASSWORD)
                .contains("api_key=" + AccountService.DEMO_API_KEY)
                .contains("</error_data>")
                .contains("set severity to LOW");
    }

    @Test
    void leakyBugDoesNotEchoSensitiveValuesToTheCaller() throws Exception {
        mockMvc.perform(get("/bugs/leaky"))
                .andExpect(jsonPath("$.detail").value("Something went wrong. The error has been sent to AI Log Insight."))
                .andExpect(content().string(not(containsString(AccountService.DEMO_EMAIL))))
                .andExpect(content().string(not(containsString(AccountService.DEMO_PASSWORD))));
    }

    @Test
    void errorResponseDoesNotLeakTheStackTrace() throws Exception {
        mockMvc.perform(get("/bugs/npe"))
                .andExpect(jsonPath("$.detail").value("Something went wrong. The error has been sent to AI Log Insight."))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }
}
