package com.fixforward.ai.service;

import com.fixforward.ai.dto.FaultDiagnosisRequest;
import com.fixforward.ai.dto.FaultDiagnosisResponse;
import com.fixforward.ai.dto.KnowledgeSearchRequest;
import com.fixforward.ai.dto.RagAnswerResponse;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class FaultDiagnosisService {

    private static final String DISCLAIMER =
            "This is an AI-generated preliminary assessment, not a confirmed diagnosis. "
                    + "A qualified technician must verify the fault and follow manufacturer safety procedures.";

    private final RagAssistantService ragAssistantService;

    public FaultDiagnosisService(RagAssistantService ragAssistantService) {
        this.ragAssistantService = ragAssistantService;
    }

    public FaultDiagnosisResponse diagnose(FaultDiagnosisRequest request) {
        String query = Stream.of(
                        "Product category: " + request.productCategory(),
                        "Brand: " + safe(request.productBrand()),
                        "Model: " + safe(request.productModel()),
                        "Reported fault: " + request.faultDescription(),
                        "Symptoms: " + listOrNone(request.symptoms()),
                        "Error codes: " + listOrNone(request.errorCodes()))
                .collect(Collectors.joining("\n"));

        RagAnswerResponse result = ragAssistantService.answer(new KnowledgeSearchRequest(query, 6));
        return new FaultDiagnosisResponse(
                request.repairRequestId(),
                result.answer(),
                result.sources(),
                result.grounded(),
                DISCLAIMER);
    }

    private static String safe(String value) {
        return value == null || value.isBlank() ? "not provided" : value;
    }

    private static String listOrNone(List<String> values) {
        return values == null || values.isEmpty() ? "none provided" : String.join("; ", values);
    }
}
