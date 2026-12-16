package com.fixforward.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.InputStream;
import java.util.Properties;

import org.junit.jupiter.api.Test;

class OpenAiConfigurationTests {
    @Test
    void usesTheOfficialOpenAiEndpointByDefault() throws Exception {
        Properties properties = loadApplicationProperties();
        assertFalse(properties.containsKey("spring.ai.openai.base-url"));
        assertEquals("${OPENAI_BASE_URL:https://api.openai.com}",
                properties.getProperty("spring.ai.openai.chat.base-url"));
    }

    @Test
    void embeddingEndpointCanBeOverriddenForDeterministicIntegrationTests() throws Exception {
        Properties properties = loadApplicationProperties();
        assertEquals("${OPENAI_EMBEDDING_BASE_URL:https://api.openai.com}",
                properties.getProperty("spring.ai.openai.embedding.base-url"));
    }

    @Test
    void resolvesChatAndEmbeddingKeysFromOpenAiEnvironmentVariable() throws Exception {
        Properties properties = loadApplicationProperties();
        assertEquals("${OPENAI_API_KEY:}", properties.getProperty("spring.ai.openai.api-key"));
        assertEquals("${OPENAI_API_KEY:}", properties.getProperty("spring.ai.openai.chat.api-key"));
        assertEquals("${OPENAI_API_KEY:}", properties.getProperty("spring.ai.openai.embedding.api-key"));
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
