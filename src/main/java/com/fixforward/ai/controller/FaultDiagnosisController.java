package com.fixforward.ai.controller;

import com.fixforward.ai.dto.FaultDiagnosisRequest;
import com.fixforward.ai.dto.FaultDiagnosisResponse;
import com.fixforward.ai.service.FaultDiagnosisService;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/fault-diagnoses", produces = MediaType.APPLICATION_JSON_VALUE)
public class FaultDiagnosisController {

    private final FaultDiagnosisService faultDiagnosisService;

    public FaultDiagnosisController(FaultDiagnosisService faultDiagnosisService) {
        this.faultDiagnosisService = faultDiagnosisService;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public FaultDiagnosisResponse diagnose(@Valid @RequestBody FaultDiagnosisRequest request) {
        return faultDiagnosisService.diagnose(request);
    }
}
