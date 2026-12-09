package com.fixforward.ai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fixforward.ai.config.LifecycleExplanationSecurityConfiguration;
import com.fixforward.ai.dto.LifecycleExplanationResponse;
import com.fixforward.ai.service.LifecycleExplanationOrchestrationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = LifecycleExplanationController.class)
@Import({
        LifecycleExplanationSecurityConfiguration.class,
        LifecycleExplanationExceptionHandler.class
})
class LifecycleExplanationControllerTests {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    LifecycleExplanationOrchestrationService service;

    @Test
    void requiresLifecycleExplanationScope() throws Exception {
        mvc.perform(post("/api/v1/lifecycle-explanations")
                        .with(jwt().authorities(new SimpleGrantedAuthority("SCOPE_quotation.read")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isForbidden());
    }

    @Test
    void acceptsValidRequestWithRequiredScope() throws Exception {
        when(service.explain(any())).thenReturn(
                new LifecycleExplanationResponse("Summary", "Consider repair.", "Advisory only."));

        mvc.perform(post("/api/v1/lifecycle-explanations")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority("SCOPE_lifecycle.explanation.write")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validRequest()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Summary"))
                .andExpect(jsonPath("$.disclaimer").value("Advisory only."));
    }

    @Test
    void rejectsInvalidRequestEvenWithRequiredScope() throws Exception {
        mvc.perform(post("/api/v1/lifecycle-explanations")
                        .with(jwt().authorities(
                                new SimpleGrantedAuthority("SCOPE_lifecycle.explanation.write")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"assessmentId":"not-a-uuid","rankedOptions":[]}
                                """))
                .andExpect(status().isBadRequest());
    }

    private String validRequest() {
        return """
                {
                  "assessmentId":"aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                  "productId":"bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
                  "conditionScore":80,
                  "ageYears":2,
                  "currency":"EUR",
                  "rankedOptions":[{
                    "type":"REPAIR",
                    "rank":1,
                    "feasible":true,
                    "netValue":400.00,
                    "deterministicExplanation":"Estimated value is supplied savings."
                  }]
                }
                """;
    }
}
