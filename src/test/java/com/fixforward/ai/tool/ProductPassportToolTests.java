package com.fixforward.ai.tool;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.UUID;

import com.fixforward.ai.client.ProductServiceClient;
import com.fixforward.ai.dto.ProductPassportDto;
import com.fixforward.ai.dto.ProductPassportDto;
import org.junit.jupiter.api.Test;

class ProductPassportToolTests {

    @Test
    void retrievesOnlyTheRequestBoundProductUsingTheRequestCustomerToken() {
        ProductServiceClient client = org.mockito.Mockito.mock(ProductServiceClient.class);
        UUID authorizedProductId = UUID.randomUUID();
        String customerToken = "opaque-customer-token";
        ProductPassportDto expected = new ProductPassportDto(null, java.util.List.of());
        when(client.getProductPassport(authorizedProductId, customerToken))
                .thenReturn(expected);

        ProductPassportTool tool = new ProductPassportTool(
                client, authorizedProductId, customerToken);

        assertFalse(tool.wasInvoked());

        ProductPassportDto actual = tool.getCurrentProductPassport();

        assertSame(expected, actual);
        assertTrue(tool.wasInvoked());
        verify(client).getProductPassport(authorizedProductId, customerToken);
    }

    @Test
    void failedAuthorizedLookupDoesNotMarkToolAsSuccessfullyInvoked() {
        ProductServiceClient client = org.mockito.Mockito.mock(ProductServiceClient.class);
        UUID authorizedProductId = UUID.randomUUID();
        String customerToken = "opaque-customer-token";
        when(client.getProductPassport(authorizedProductId, customerToken))
                .thenThrow(new IllegalStateException("Product Service unavailable"));

        ProductPassportTool tool = new ProductPassportTool(
                client, authorizedProductId, customerToken);

        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, tool::getCurrentProductPassport);

        assertFalse(tool.wasInvoked());
        verify(client).getProductPassport(authorizedProductId, customerToken);
    }
}
