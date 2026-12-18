package com.epam.loganalyser.server.ai;

import java.util.List;

/**
 * Low-level chat completions call, shared by every AI feature. Implementations mask sensitive data in the
 * messages before sending them and record usage for every call, including failed ones.
 */
public interface ChatClient {

    /**
     * @throws InsightException if the model cannot be reached or returns no usable reply
     */
    ChatCompletion complete(List<ChatMessage> messages, ChatOptions options);
}
