package com.fixforward.ai.controller;
import com.fixforward.ai.dto.*;
import com.fixforward.ai.service.MaintenanceRecommendationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.UUID;
@RestController
@RequestMapping("/api/v1/maintenance-recommendations")
public class MaintenanceRecommendationController {
    private final MaintenanceRecommendationService service;
    public MaintenanceRecommendationController(MaintenanceRecommendationService service){this.service=service;}
    @PostMapping("/{productId}/ask")
    public MaintenanceRecommendationResponse ask(@PathVariable UUID productId,@AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MaintenanceQuestionRequest request){
        if(jwt==null)throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Customer authentication is required.");
        String userId=jwt.getClaimAsString("userId");
        if(userId==null||userId.isBlank())throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Customer identity is missing.");
        return service.recommend(productId,userId,jwt.getTokenValue(),request.question());
    }
}
