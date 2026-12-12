package com.fixforward.ai.service;

import com.fixforward.ai.client.OpenAiVisionClient;
import com.fixforward.ai.dto.ProductIdentificationResponse;
import org.springframework.stereotype.Service;

@Service
public class ProductIdentificationService {

    private static final String DISCLAIMER =
            "Visual identification is an estimate, not proof of product identity, ownership, authenticity or warranty. "
                    + "The customer must confirm the suggested category, brand and model before registration.";

    private final OpenAiVisionClient visionClient;

    public ProductIdentificationService(OpenAiVisionClient visionClient) {
        this.visionClient = visionClient;
    }

    public ProductIdentificationResponse identify(byte[] image, String contentType, String question) {
        return new ProductIdentificationResponse(
                visionClient.identify(image, contentType, question),
                true,
                DISCLAIMER);
    }
}
