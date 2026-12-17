package com.epam.loganalyser.server.web.dashboard;

import com.epam.loganalyser.server.ask.AgentStep;
import com.epam.loganalyser.server.ask.AskAnswer;
import com.epam.loganalyser.server.ask.AskService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AskController.class)
class AskControllerTest {

    private static final String QUESTION = "Which service has the most unanalysed errors?";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AskService askService;

    @BeforeEach
    void setUp() {
        when(askService.isAvailable()).thenReturn(true);
        when(askService.maxQuestionLength()).thenReturn(500);
    }

    @Test
    void showsTheQuestionForm() throws Exception {
        mockMvc.perform(get("/ask"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Ask your errors")))
                .andExpect(content().string(containsString("<textarea")))
                .andExpect(content().string(containsString("name=\"question\"")))
                .andExpect(content().string(containsString("maxlength=\"500\"")))
                .andExpect(content().string(containsString("action=\"/ask\"")))
                .andExpect(content().string(not(containsString("INSIGHT_AI_PROVIDER=dial"))))
                .andExpect(content().string(not(containsString("Agent trace"))));
    }

    @Test
    void showsTheExampleQuestions() throws Exception {
        ResultActions result = mockMvc.perform(get("/ask")).andExpect(status().isOk());

        for (String example : AskController.EXAMPLE_QUESTIONS) {
            result.andExpect(content().string(containsString(example)));
        }
    }

    @Test
    void explainsHowToEnableAskWhenNoModelIsAvailable() throws Exception {
        when(askService.isAvailable()).thenReturn(false);

        mockMvc.perform(get("/ask"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("INSIGHT_AI_PROVIDER=dial")))
                .andExpect(content().string(containsString("disabled")))
                .andExpect(content().string(not(containsString("link-button"))));
    }

    @Test
    void showsTheSetupNoticeInsteadOfAnErrorWhenTheModelGoesAwayMidRequest() throws Exception {
        when(askService.ask(anyString())).thenThrow(new IllegalStateException("Ask your errors needs INSIGHT_AI_PROVIDER=dial"));

        mockMvc.perform(post("/ask").param("question", QUESTION))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("INSIGHT_AI_PROVIDER=dial")))
                .andExpect(content().string(not(containsString("Agent trace"))));
    }

    @Test
    void doesNotAskWhenNoModelIsAvailable() throws Exception {
        when(askService.isAvailable()).thenReturn(false);

        mockMvc.perform(post("/ask").param("question", QUESTION))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("INSIGHT_AI_PROVIDER=dial")))
                .andExpect(content().string(containsString(QUESTION)))
                .andExpect(content().string(not(containsString("Agent trace"))));

        verify(askService, never()).ask(anyString());
    }

    @Test
    void showsTheAnswerAndTheAgentTrace() throws Exception {
        when(askService.ask(QUESTION)).thenReturn(new AskAnswer(QUESTION, AskAnswer.Status.ANSWERED,
                "payment-service has 4 unanalysed errors.", null,
                List.of(new AgentStep(1, 1, "run_readonly_sql", "SELECT count(*) FROM error_group", "1 row", true),
                        new AgentStep(2, 2, "get_error_group", "{\"fingerprint\":\"0123456789abcdef\"}",
                                "Query rejected: Only SELECT statements are allowed.", false)),
                3, 2));

        mockMvc.perform(post("/ask").param("question", QUESTION))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("payment-service has 4 unanalysed errors.")))
                .andExpect(content().string(containsString("Agent trace")))
                .andExpect(content().string(containsString("run_readonly_sql")))
                .andExpect(content().string(containsString("SELECT count(*) FROM error_group")))
                .andExpect(content().string(containsString("1 row")))
                .andExpect(content().string(containsString("get_error_group")))
                .andExpect(content().string(containsString("Only SELECT statements are allowed.")))
                .andExpect(content().string(containsString(">OK<")))
                .andExpect(content().string(containsString(">Error<")))
                .andExpect(content().string(containsString("3 model calls")))
                .andExpect(content().string(containsString("2 tool calls")))
                .andExpect(content().string(containsString("2 values masked in tool results")));

        verify(askService).ask(QUESTION);
    }

    @Test
    void keepsTheQuestionInTheBoxAfterAsking() throws Exception {
        when(askService.ask(QUESTION)).thenReturn(answered("Done."));

        mockMvc.perform(post("/ask").param("question", QUESTION))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(">" + QUESTION + "</textarea>")));
    }

    @Test
    void saysSoWhenTheModelAnsweredWithoutCallingATool() throws Exception {
        when(askService.ask(QUESTION)).thenReturn(answered("There are no errors."));

        mockMvc.perform(post("/ask").param("question", QUESTION))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("There are no errors.")))
                .andExpect(content().string(containsString("The model answered without calling a tool.")))
                .andExpect(content().string(containsString("1 model call<")))
                .andExpect(content().string(containsString("0 tool calls")))
                .andExpect(content().string(not(containsString("values masked"))));
    }

    @ParameterizedTest
    @EnumSource(value = AskAnswer.Status.class, names = {"STEP_LIMIT_REACHED", "FAILED"})
    void showsTheErrorWhenThereIsNoAnswer(AskAnswer.Status status) throws Exception {
        String error = "No answer because of " + status;
        when(askService.ask(QUESTION)).thenReturn(new AskAnswer(QUESTION, status, null, error,
                List.of(new AgentStep(1, 1, "run_readonly_sql", "SELECT 1 FROM error_group", "1 row", true)), 2, 0));

        mockMvc.perform(post("/ask").param("question", QUESTION))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(error)))
                .andExpect(content().string(not(containsString("class=\"answer\""))))
                .andExpect(content().string(containsString("Agent trace")))
                .andExpect(content().string(containsString("SELECT 1 FROM error_group")));
    }

    @Test
    void showsTheMessageOfAnInvalidQuestion() throws Exception {
        when(askService.ask("  ")).thenThrow(new IllegalArgumentException("Enter a question."));

        mockMvc.perform(post("/ask").param("question", "  "))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter a question.")))
                .andExpect(content().string(not(containsString("Agent trace"))));
    }

    @Test
    void treatsAMissingQuestionAsBlank() throws Exception {
        when(askService.ask("")).thenThrow(new IllegalArgumentException("Enter a question."));

        mockMvc.perform(post("/ask"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enter a question.")));
    }

    @Test
    void escapesHtmlInTheAnswerAndTheQuestion() throws Exception {
        String question = "</textarea><script>alert(2)</script>";
        when(askService.ask(question)).thenReturn(answered("<script>alert(1)</script>"));

        mockMvc.perform(post("/ask").param("question", question))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;script&gt;alert(1)&lt;/script&gt;")))
                .andExpect(content().string(containsString("&lt;/textarea&gt;&lt;script&gt;alert(2)")))
                .andExpect(content().string(not(containsString("<script>alert"))));
    }

    private static AskAnswer answered(String answer) {
        return new AskAnswer(QUESTION, AskAnswer.Status.ANSWERED, answer, null, List.of(), 1, 0);
    }
}
