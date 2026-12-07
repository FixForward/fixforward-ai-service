package com.fixforward.ai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fixforward.ai.dto.QuotationAnalysisRequest;
import com.fixforward.ai.dto.QuotationAnalysisResponse;
import com.fixforward.ai.service.QuotationAnalysisOrchestrationService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(properties = "fixforward.security.service-token=test-token", controllers = QuotationAnalysisController.class)
@Import(QuotationAnalysisExceptionHandler.class)
class QuotationAnalysisControllerTests {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @MockitoBean QuotationAnalysisOrchestrationService service;

    @Test
    void acceptsValidQuotationAnalysisRequest() throws Exception {
        when(service.analyze(any())).thenReturn(new QuotationAnalysisResponse(
                "Summary", "Price detail", "Value detail", List.of(), List.of(),
                "Ask provider", "Advisory only"));
        var item = new QuotationAnalysisRequest.Item("PART", "Pump",
                BigDecimal.ONE, new BigDecimal("10"), new BigDecimal("10"));
        var request = new QuotationAnalysisRequest(UUID.randomUUID(), UUID.randomUUID(),
                "EUR", new BigDecimal("10"), new BigDecimal("2"), new BigDecimal("12"), List.of(item));

        mvc.perform(post("/api/v1/quotation-analyses")
                .header("X-Service-Token", "test-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value("Summary"))
                .andExpect(jsonPath("$.disclaimer").value("Advisory only"));
    }

    @Test
    void rejectsInvalidRequest() throws Exception {
        mvc.perform(post("/api/v1/quotation-analyses")
                .header("X-Service-Token", "test-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsBytes(Map.of("currency", "bad", "items", List.of()))))
                .andExpect(status().isBadRequest());
    }
}
