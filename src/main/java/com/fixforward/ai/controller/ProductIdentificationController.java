package com.fixforward.ai.controller;

import com.fixforward.ai.dto.ProductIdentificationResponse;
import com.fixforward.ai.service.ProductIdentificationService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping(path = "/api/v1/product-identification", produces = MediaType.APPLICATION_JSON_VALUE)
public class ProductIdentificationController {

    private final ProductIdentificationService identificationService;

    public ProductIdentificationController(ProductIdentificationService identificationService) {
        this.identificationService = identificationService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ProductIdentificationResponse identify(
            @RequestPart("image") MultipartFile image,
            @RequestParam(value = "question", required = false) String question) throws IOException {
        if (image == null || image.isEmpty()) {
            throw new IllegalArgumentException("An image upload is required.");
        }
        if (question != null && question.length() > 500) {
            throw new IllegalArgumentException("Question must not exceed 500 characters.");
        }
        return identificationService.identify(image.getBytes(), image.getContentType(), question);
    }
}
