package com.fixforward.ai;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class AiChatClientConfigurationTests {

    @Autowired
    private ChatClient chatClient;

    @Test
    void sharedChatClientBeanIsAvailable() {
        assertNotNull(chatClient, "Spring AI ChatClient must be available for AI components");
    }
}
