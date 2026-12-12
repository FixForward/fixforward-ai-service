package com.fixforward.ai.service;

import com.fixforward.ai.dto.FaultDiagnosisRequest;
import com.fixforward.ai.dto.KnowledgeSearchRequest;
import com.fixforward.ai.dto.RagAnswerResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

class FaultDiagnosisServiceTests {

    @Test
    void buildsDiagnosisQueryFromRepairRequestAndPreservesGrounding() {
        RagAssistantService rag = mock(RagAssistantService.class);
        FaultDiagnosisService service = new FaultDiagnosisService(rag);
        UUID repairRequestId = UUID.randomUUID();
        when(rag.answer(argThat(request -> request.topK() == 6
                && request.query().contains("Product category: Washing machine")
                && request.query().contains("Brand: ExampleBrand")
                && request.query().contains("Error codes: E17"))))
                .thenReturn(new RagAnswerResponse("Possible cause: blocked inlet. [Manual]", List.of(), true));

        var result = service.diagnose(new FaultDiagnosisRequest(
                repairRequestId, "Washing machine", "ExampleBrand", "Model A",
                "Water is not entering the drum.", List.of("No fill after start"), List.of("E17")));

        assertEquals(repairRequestId, result.repairRequestId());
        assertTrue(result.grounded());
        assertTrue(result.disclaimer().contains("not a confirmed diagnosis"));
        verify(rag).answer(any(KnowledgeSearchRequest.class));
    }

    @Test
    void returnsUngroundedWhenTechnicalSourcesAreUnavailable() {
        RagAssistantService rag = mock(RagAssistantService.class);
        when(rag.answer(any())).thenReturn(new RagAnswerResponse("No approved source found.", List.of(), false));

        var result = new FaultDiagnosisService(rag).diagnose(new FaultDiagnosisRequest(
                UUID.randomUUID(), "Appliance", null, null, "Unexpected noise", List.of(), List.of()));

        assertFalse(result.grounded());
    }
}
