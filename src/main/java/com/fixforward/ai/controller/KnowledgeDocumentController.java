package com.fixforward.ai.controller;

import com.fixforward.ai.dto.KnowledgeDocumentIndexedResponse;
import com.fixforward.ai.dto.KnowledgeDocumentRequest;
import com.fixforward.ai.service.KnowledgeDocumentIndexingService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/knowledge-documents", produces = MediaType.APPLICATION_JSON_VALUE)
public class KnowledgeDocumentController {

    private final KnowledgeDocumentIndexingService indexingService;

    public KnowledgeDocumentController(KnowledgeDocumentIndexingService indexingService) {
        this.indexingService = indexingService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public KnowledgeDocumentIndexedResponse index(@Valid @RequestBody KnowledgeDocumentRequest request) {
        return indexingService.index(request);
    }
}
