package com.fixforward.ai.controller;

import com.fixforward.ai.dto.LifecycleExplanationRequest;
import com.fixforward.ai.dto.LifecycleExplanationResponse;
import com.fixforward.ai.service.LifecycleExplanationOrchestrationService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Internal lifecycle explanation API. Requires the configured internal service token. */
@RestController
@RequestMapping(path = "/api/v1/lifecycle-explanations", produces = MediaType.APPLICATION_JSON_VALUE)
public class LifecycleExplanationController {
    private final LifecycleExplanationOrchestrationService service;

    public LifecycleExplanationController(LifecycleExplanationOrchestrationService service) {
        this.service = service;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public LifecycleExplanationResponse explain(@Valid @RequestBody LifecycleExplanationRequest request) {
        return service.explain(request);
    }
}
