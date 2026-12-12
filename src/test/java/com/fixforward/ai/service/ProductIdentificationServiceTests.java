package com.fixforward.ai.service;

import com.fixforward.ai.client.OpenAiVisionClient;
import com.fixforward.ai.dto.ProductIdentificationResult;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ProductIdentificationServiceTests {

    @Test
    void requiresCustomerConfirmationForEveryVisualIdentification() {
        OpenAiVisionClient client = mock(OpenAiVisionClient.class);
        when(client.identify(any(), eq("image/jpeg"), any())).thenReturn(
                new ProductIdentificationResult("Refrigerator", "ExampleBrand", null,
                        0.74, "Silver refrigerator with top freezer.",
                        List.of("Visible ExampleBrand logo"), List.of("Similar model family"),
                        List.of("Exact model is not visible.")));

        var result = new ProductIdentificationService(client)
                .identify(new byte[] {1, 2}, "image/jpeg", "Identify");

        assertTrue(result.customerConfirmationRequired());
        assertTrue(result.disclaimer().contains("must confirm"));
        assertEquals(0.74, result.identification().confidence());
    }
}
