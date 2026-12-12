package com.fixforward.ai.client;

import com.fixforward.ai.dto.ProductPassportDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class ProductServiceClient {

    private final RestClient restClient;

    public ProductServiceClient(
            RestClient.Builder builder,
            @Value("${fixforward.services.product.base-url}") String baseUrl) {
        this.restClient = builder.baseUrl(baseUrl).build();
    }

    public ProductPassportDto getProductPassport(UUID productId, String customerAccessToken) {
        ProductPassportDto response = restClient.get()
                .uri("/api/products/{productId}/passport", productId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + customerAccessToken)
                .retrieve()
                .body(ProductPassportDto.class);
        if (response == null || response.product() == null
                || !productId.equals(response.product().id())) {
            throw new IllegalStateException("Product Service returned an invalid passport response.");
        }
        return response;
    }
}
