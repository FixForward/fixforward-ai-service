package com.fixforward.ai.controller;

import com.fixforward.ai.dto.ProductPassportAssistantResponse;
import com.fixforward.ai.dto.ProductPassportQuestionRequest;
import com.fixforward.ai.service.ProductPassportAssistantService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.UUID;

@RestController
@RequestMapping(path = "/api/v1/product-passport", produces = MediaType.APPLICATION_JSON_VALUE)
public class ProductPassportAssistantController {

    private final ProductPassportAssistantService assistantService;

    public ProductPassportAssistantController(ProductPassportAssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @PostMapping(path = "/{productId}/ask", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ProductPassportAssistantResponse ask(
            @PathVariable UUID productId,
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ProductPassportQuestionRequest request) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
        }
        String userId = jwt.getClaimAsString("userId");
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer identity is missing.");
        }
        return assistantService.answer(productId, userId, jwt.getTokenValue(), request.question());
    }
}
