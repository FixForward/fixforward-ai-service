package com.fixforward.ai.tool;

import com.fixforward.ai.client.ProductServiceClient;
import com.fixforward.ai.dto.ProductPassportDto;
import org.springframework.ai.tool.annotation.Tool;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Request-scoped tool. Its product ID and customer token are fixed by the
 * authenticated HTTP request; the model cannot provide or change either.
 */
public class ProductPassportTool {

    private final ProductServiceClient productServiceClient;
    private final UUID authorizedProductId;
    private final String customerAccessToken;
    private final AtomicBoolean invoked = new AtomicBoolean(false);

    public ProductPassportTool(
            ProductServiceClient productServiceClient,
            UUID authorizedProductId,
            String customerAccessToken) {
        this.productServiceClient = productServiceClient;
        this.authorizedProductId = authorizedProductId;
        this.customerAccessToken = customerAccessToken;
    }

    @Tool(name = "get_current_product_passport",
            description = "Retrieve the product passport and service-history references for the one product selected by the authenticated customer. This tool accepts no product ID; it can only access the product already bound to this request.")
    public ProductPassportDto getCurrentProductPassport() {
        ProductPassportDto passport = productServiceClient.getProductPassport(
                authorizedProductId, customerAccessToken);
        invoked.set(true);
        return passport;
    }

    public boolean wasInvoked() {
        return invoked.get();
    }
}
