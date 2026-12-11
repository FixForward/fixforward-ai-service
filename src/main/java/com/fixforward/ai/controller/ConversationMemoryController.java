package com.fixforward.ai.controller;
import com.fixforward.ai.dto.*;
import com.fixforward.ai.service.ConversationMemoryAssistantService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
@RestController
@RequestMapping("/api/v1/conversations")
public class ConversationMemoryController {
    private final ConversationMemoryAssistantService service;
    public ConversationMemoryController(ConversationMemoryAssistantService service){this.service=service;}
    @PostMapping @ResponseStatus(HttpStatus.CREATED)
    public ConversationCreatedResponse create(@AuthenticationPrincipal Jwt jwt){
        return new ConversationCreatedResponse(service.create(owner(jwt)));
    }
    @PostMapping("/{conversationId}/ask")
    public ConversationAnswerResponse ask(@PathVariable UUID conversationId,@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ConversationQuestionRequest request){
        return service.ask(owner(jwt),conversationId,request.question());
    }
    private UUID owner(Jwt jwt){
        if(jwt==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Customer authentication is required.");
        try{return UUID.fromString(jwt.getClaimAsString("userId"));}
        catch(RuntimeException ex){throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"A valid customer identity is required.");}
    }
}
