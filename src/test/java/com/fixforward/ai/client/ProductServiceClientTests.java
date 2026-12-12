package com.fixforward.ai.client;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.test.web.client.MockRestServiceServer;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class ProductServiceClientTests {

    @Test
    void forwardsOriginalCustomerTokenToExistingOwnershipEnforcingProductEndpoint() {
        UUID productId = UUID.randomUUID();
        String token = "original-customer-jwt";
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ProductServiceClient client = new ProductServiceClient(builder, "http://product-service");

        String body = """
                {
                  "product": {
                    "id": "%s",
                    "name": "Washer",
                    "description": "Front-load washer",
                    "serialNumber": "SERIAL-123",
                    "categoryId": null,
                    "modelId": null,
                    "createdAt": null,
                    "updatedAt": null,
                    "warrantyStartDate": null,
                    "warrantyEndDate": null,
                    "warrantyProvider": "Example Provider",
                    "warrantyStatus": "ACTIVE"
                  },
                  "historyReferences": []
                }
                """.formatted(productId);

        server.expect(requestTo("http://product-service/api/products/" + productId + "/passport"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", "Bearer " + token))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        var passport = client.getProductPassport(productId, token);

        assertEquals(productId, passport.product().id());
        assertEquals("Washer", passport.product().name());
        server.verify();
    }

    @Test
    void rejectsAResponseForAProductOtherThanTheAuthorizedRouteProduct() {
        UUID requestedProductId = UUID.randomUUID();
        UUID differentProductId = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ProductServiceClient client = new ProductServiceClient(builder, "http://product-service");
        String body = """
                {"product":{"id":"%s","name":"Other product"},"historyReferences":[]}
                """.formatted(differentProductId);

        server.expect(requestTo("http://product-service/api/products/" + requestedProductId + "/passport"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThrows(IllegalStateException.class,
                () -> client.getProductPassport(requestedProductId, "customer-token"));
        server.verify();
    }

    @Test
    void propagatesProductServiceOwnershipDenial() {
        UUID productId = UUID.randomUUID();
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        ProductServiceClient client = new ProductServiceClient(builder, "http://product-service");

        server.expect(requestTo("http://product-service/api/products/" + productId + "/passport"))
                .andExpect(header("Authorization", "Bearer customer-token"))
                .andRespond(withStatus(org.springframework.http.HttpStatus.FORBIDDEN));

        assertThrows(HttpClientErrorException.Forbidden.class,
                () -> client.getProductPassport(productId, "customer-token"));
        server.verify();
    }
}
