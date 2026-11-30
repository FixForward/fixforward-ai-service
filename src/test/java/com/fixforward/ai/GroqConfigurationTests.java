package com.fixforward.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.util.Properties;

import org.junit.jupiter.api.Test;

class GroqConfigurationTests {
    @Test
    void usesGroqOpenAiCompatibleEndpoint() throws Exception {
        Properties properties = loadApplicationProperties();
        assertEquals("https://api.groq.com/openai/v1", properties.getProperty("spring.ai.openai.base-url"));
    }

    @Test
    void resolvesApiKeyFromGroqEnvironmentVariable() throws Exception {
        Properties properties = loadApplicationProperties();
        assertEquals("${GROQ_API_KEY:}", properties.getProperty("spring.ai.openai.api-key"));
    }

    @Test
    void modelCanBeSelectedThroughEnvironmentVariable() throws Exception {
        Properties properties = loadApplicationProperties();
        assertEquals("${GROQ_CHAT_MODEL:openai/gpt-oss-120b}", properties.getProperty("spring.ai.openai.chat.model"));
    }

    private Properties loadApplicationProperties() throws Exception {
        Properties properties = new Properties();
        try (InputStream input = getClass().getResourceAsStream("/application.properties")) {
            assertNotNull(input, "application.properties must be available on the test classpath");
            properties.load(input);
        }
        return properties;
    }
}
