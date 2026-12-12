package com.fixforward.ai.service;

import com.fixforward.ai.client.ProductServiceClient;
import com.fixforward.ai.dto.ProductPassportDto;
import com.fixforward.ai.dto.ProductPassportProductDto;
import com.fixforward.ai.tool.ProductPassportTool;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ProductPassportAssistantServiceTests {

    private ChatClient chatClient;
    private ChatClient.ChatClientRequestSpec requestSpec;
    private ChatClient.CallResponseSpec responseSpec;
    private ProductServiceClient productServiceClient;

    @BeforeEach
    void setUp() {
        chatClient = mock(ChatClient.class);
        requestSpec = mock(ChatClient.ChatClientRequestSpec.class);
        responseSpec = mock(ChatClient.CallResponseSpec.class);
        productServiceClient = mock(ProductServiceClient.class);
        when(chatClient.prompt()).thenReturn(requestSpec);
        when(requestSpec.system(anyString())).thenReturn(requestSpec);
        when(requestSpec.user(anyString())).thenReturn(requestSpec);
        when(requestSpec.tools(any())).thenReturn(requestSpec);
        when(requestSpec.call()).thenReturn(responseSpec);
    }

    @Test
    void bindsToolToAuthenticatedProductAndForwardsCustomerToken() {
        UUID productId = UUID.randomUUID();
        String userId = UUID.randomUUID().toString();
        String token = "signed-customer-token";
        ProductPassportDto passport = new ProductPassportDto(
                new ProductPassportProductDto(productId, "Washer", "Front-load washer",
                        "SERIAL-123", UUID.randomUUID(), UUID.randomUUID(),
                        LocalDateTime.now(), LocalDateTime.now(),
                        LocalDate.now().minusYears(1), LocalDate.now().plusYears(1),
                        "Example Provider", "ACTIVE"),
                List.of());
        when(productServiceClient.getProductPassport(productId, token)).thenReturn(passport);
        when(responseSpec.content()).thenReturn("Your product passport records an active warranty.");

        AtomicReference<ProductPassportTool> capturedTool = new AtomicReference<>();
        doAnswer(invocation -> {
            // Mockito may expose a vararg as the single tool or as its packed array.
            Object candidate = invocation.getArguments()[0];
            if (candidate instanceof Object[] tools) {
                candidate = tools[0];
            }
            capturedTool.set((ProductPassportTool) candidate);
            return requestSpec;
        }).when(requestSpec).tools(any());

        when(requestSpec.call()).thenAnswer(invocation -> {
            capturedTool.get().getCurrentProductPassport();
            return responseSpec;
        });

        var result = new ProductPassportAssistantService(chatClient, productServiceClient)
                .answer(productId, userId, token, "What warranty is recorded?");

        assertTrue(result.productDataRetrieved());
        assertTrue(result.grounded());
        verify(productServiceClient).getProductPassport(productId, token);
    }

    @Test
    void refusesToPresentAnswerWhenModelDoesNotCallAuthorizedDataTool() {
        UUID productId = UUID.randomUUID();
        when(responseSpec.content()).thenReturn("It is probably under warranty.");

        var result = new ProductPassportAssistantService(chatClient, productServiceClient)
                .answer(productId, UUID.randomUUID().toString(), "signed-token", "Is it under warranty?");

        assertFalse(result.productDataRetrieved());
        assertFalse(result.grounded());
        verifyNoInteractions(productServiceClient);
    }

    @Test
    void rejectsMissingOrInvalidAuthenticatedUserIdentity() {
        var service = new ProductPassportAssistantService(chatClient, productServiceClient);
        assertThrows(org.springframework.security.access.AccessDeniedException.class,
                () -> service.answer(UUID.randomUUID(), "not-a-uuid", "token", "question"));
        verifyNoInteractions(productServiceClient, chatClient);
    }
}
