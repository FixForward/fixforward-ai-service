package com.fixforward.ai.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class OpenAiVisionClientTests {

    @Test
    void sendsImageAsInlineDataAndParsesStructuredIdentification() throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiVisionClient client = new OpenAiVisionClient(
                builder, new ObjectMapper(), "https://api.openai.com", "test-key", "gpt-4o-mini", 1024 * 1024);
        String modelJson = """
                {
                  "category": "Washing machine",
                  "brand": "ExampleBrand",
                  "model": null,
                  "confidence": 0.82,
                  "visualDescription": "White front-load washing machine.",
                  "visibleEvidence": ["Circular front door", "ExampleBrand logo"],
                  "alternatives": [],
                  "caveats": ["Model number is not visible."]
                }
                """;
        String response = new ObjectMapper().writeValueAsString(Map.of(
                "choices", List.of(Map.of("message", Map.of("content", modelJson)))));

        server.expect(requestTo("https://api.openai.com/v1/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer test-key"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("data:image/png;base64,")))
                .andRespond(withSuccess(response, MediaType.APPLICATION_JSON));

        var result = client.identify(new byte[] {1, 2, 3}, "image/png", "What is this?");

        assertEquals("Washing machine", result.category());
        assertEquals("ExampleBrand", result.brand());
        assertEquals(0.82, result.confidence());
        assertTrue(result.caveats().contains("Model number is not visible."));
        server.verify();
    }

    @Test
    void rejectsUnsupportedMimeTypesBeforeCallingProvider() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiVisionClient client = new OpenAiVisionClient(
                builder, new ObjectMapper(), "https://api.openai.com", "test-key", "gpt-4o-mini", 1024);

        assertThrows(IllegalArgumentException.class,
                () -> client.identify(new byte[] {1}, "image/svg+xml", "identify"));
        server.verify();
    }

    @Test
    void rejectsOversizedImageBeforeCallingProvider() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiVisionClient client = new OpenAiVisionClient(
                builder, new ObjectMapper(), "https://api.openai.com", "test-key", "gpt-4o-mini", 2);

        assertThrows(IllegalArgumentException.class,
                () -> client.identify(new byte[] {1, 2, 3}, "image/png", "identify"));
        server.verify();
    }

    @Test
    void refusesToCallProviderWithoutConfiguredCredential() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        OpenAiVisionClient client = new OpenAiVisionClient(
                builder, new ObjectMapper(), "https://api.openai.com", "", "gpt-4o-mini", 1024);

        assertThrows(IllegalStateException.class,
                () -> client.identify(new byte[] {1}, "image/png", "identify"));
        server.verify();
    }
}
