package com.fixforward.ai.controller;

import com.fixforward.ai.dto.KnowledgeSearchRequest;
import com.fixforward.ai.dto.RagAnswerResponse;
import com.fixforward.ai.service.RagAssistantService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/knowledge-assistant", produces = MediaType.APPLICATION_JSON_VALUE)
public class RagAssistantController {

    private final RagAssistantService assistantService;

    public RagAssistantController(RagAssistantService assistantService) {
        this.assistantService = assistantService;
    }

    @PostMapping(path = "/ask", consumes = MediaType.APPLICATION_JSON_VALUE)
    public RagAnswerResponse ask(@Valid @RequestBody KnowledgeSearchRequest request) {
        return assistantService.answer(request);
    }
}
