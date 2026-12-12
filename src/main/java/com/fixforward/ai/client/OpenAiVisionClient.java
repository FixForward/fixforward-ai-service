package com.fixforward.ai.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.dto.ProductIdentificationResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Base64;
import java.util.List;
import java.util.Map;

@Component
public class OpenAiVisionClient {

    private static final long DEFAULT_MAX_IMAGE_BYTES = 8L * 1024 * 1024;
    private static final List<String> SUPPORTED_IMAGE_TYPES =
            List.of("image/jpeg", "image/png", "image/webp");

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final long maxImageBytes;

    public OpenAiVisionClient(
            RestClient.Builder builder,
            ObjectMapper objectMapper,
            @Value("${fixforward.ai.vision.base-url:https://api.openai.com}") String baseUrl,
            @Value("${fixforward.ai.vision.api-key:}") String apiKey,
            @Value("${fixforward.ai.vision.model:gpt-4o-mini}") String model,
            @Value("${fixforward.ai.vision.max-image-bytes:8388608}") long maxImageBytes) {
        this.restClient = builder.baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
        this.apiKey = apiKey == null ? "" : apiKey;
        this.model = model;
        this.maxImageBytes = maxImageBytes > 0 ? maxImageBytes : DEFAULT_MAX_IMAGE_BYTES;
    }

    public ProductIdentificationResult identify(byte[] image, String contentType, String question) {
        validateImage(image, contentType);
        if (apiKey.isBlank()) {
            throw new IllegalStateException("OpenAI Vision is not configured.");
        }

        String dataUrl = "data:" + contentType + ";base64,"
                + Base64.getEncoder().encodeToString(image);
        String prompt = """
                Identify the likely product category, brand and model from the supplied image.
                Use only visible visual evidence and readable markings. Do not guess serial numbers,
                ownership, warranty, authenticity, purchase date, or hidden specifications.
                If the brand or model is not clearly visible, return null for that field and include
                the uncertainty in caveats. Give a confidence value from 0 to 1 and list plausible
                alternatives when the image is ambiguous.
                Customer's optional question: %s

                Return only a JSON object with exactly these fields:
                category, brand, model, confidence, visualDescription, visibleEvidence, alternatives, caveats.
                Use arrays of strings for visibleEvidence, alternatives and caveats.
                """.formatted(question == null || question.isBlank() ? "Identify this product." : question);

        Map<String, Object> request = Map.of(
                "model", model,
                "temperature", 0.1,
                "messages", List.of(
                        Map.of("role", "system", "content",
                                "You are a cautious visual product identification assistant. Output valid JSON only."),
                        Map.of("role", "user", "content", List.of(
                                Map.of("type", "text", "text", prompt),
                                Map.of("type", "image_url",
                                        "image_url", Map.of("url", dataUrl))))));

        String rawResponse = restClient.post()
                .uri("/v1/chat/completions")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(request)
                .retrieve()
                .body(String.class);

        String content = extractMessageContent(rawResponse);
        if (content == null || content.isBlank()) {
            throw new IllegalStateException("OpenAI Vision returned an empty identification response.");
        }

        try {
            ProductIdentificationResult result =
                    objectMapper.readValue(content, ProductIdentificationResult.class);
            validateResult(result);
            return result;
        } catch (Exception exception) {
            throw new IllegalStateException("OpenAI Vision returned an invalid identification response.", exception);
        }
    }

    private String extractMessageContent(String rawResponse) {
        if (rawResponse == null || rawResponse.isBlank()) {
            return null;
        }
        try {
            JsonNode response = objectMapper.readTree(rawResponse);
            JsonNode content = response.path("choices").path(0).path("message").path("content");
            return content.isTextual() ? content.textValue() : null;
        } catch (Exception exception) {
            throw new IllegalStateException("OpenAI Vision returned malformed JSON.", exception);
        }
    }

    private void validateImage(byte[] image, String contentType) {
        if (image == null || image.length == 0) {
            throw new IllegalArgumentException("An image is required.");
        }
        if (image.length > maxImageBytes) {
            throw new IllegalArgumentException("Image exceeds the configured upload limit.");
        }
        if (contentType == null || !SUPPORTED_IMAGE_TYPES.contains(contentType.toLowerCase())) {
            throw new IllegalArgumentException("Only JPEG, PNG and WebP images are supported.");
        }
    }

    private static void validateResult(ProductIdentificationResult result) {
        if (result == null || result.visualDescription() == null
                || result.visualDescription().isBlank()
                || !Double.isFinite(result.confidence())
                || result.confidence() < 0.0
                || result.confidence() > 1.0) {
            throw new IllegalStateException("Vision response failed product-identification validation.");
        }
    }
}

