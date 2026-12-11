package com.fixforward.ai.controller;
import com.fixforward.ai.dto.RepairProgressAssistantResponse;
import com.fixforward.ai.dto.RepairProgressQuestionRequest;
import com.fixforward.ai.service.RepairProgressAssistantService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
@RestController
@RequestMapping(path = "/api/v1/repair-progress")
public class RepairProgressAssistantController {
    private final RepairProgressAssistantService assistantService;
    public RepairProgressAssistantController(RepairProgressAssistantService assistantService) {
        this.assistantService = assistantService;
    }
    @PostMapping("/{repairJobId}/ask")
    public RepairProgressAssistantResponse ask(@PathVariable UUID repairJobId,
            @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody RepairProgressQuestionRequest request) {
        if (jwt == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Customer authentication is required.");
        String userId = jwt.getClaimAsString("userId");
        if (userId == null || userId.isBlank())
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid customer identity is required.");
        try {
            return assistantService.answer(repairJobId, UUID.fromString(userId), request.question());
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid customer identity is required.");
        }
    }
}
