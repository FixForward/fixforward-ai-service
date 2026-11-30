package com.fixforward.ai;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class SpringAiClasspathTests {
    @Test
    void springAiChatClientApiIsAvailable() {
        assertNotNull(ChatClient.class);
    }
}
