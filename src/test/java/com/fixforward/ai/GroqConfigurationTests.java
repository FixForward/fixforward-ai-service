package com.fixforward.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.util.Properties;

import org.junit.jupiter.api.Test;

class GroqConfigurationTests {
    @Test
    void usesTheOfficialOpenAiEndpointByDefault() throws Exception {
        Properties properties = loadApplicationProperties();
        org.junit.jupiter.api.Assertions.assertFalse(properties.containsKey("spring.ai.openai.base-url"));
    }

    @Test
    void resolvesApiKeyFromOpenAiEnvironmentVariable() throws Exception {
        Properties properties = loadApplicationProperties();
        assertEquals("${OPENAI_API_KEY:}", properties.getProperty("spring.ai.openai.api-key"));
    }

    @Test
    void modelCanBeSelectedThroughOpenAiEnvironmentVariable() throws Exception {
        Properties properties = loadApplicationProperties();
        assertEquals("${OPENAI_CHAT_MODEL:gpt-4o-mini}", properties.getProperty("spring.ai.openai.chat.model"));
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
