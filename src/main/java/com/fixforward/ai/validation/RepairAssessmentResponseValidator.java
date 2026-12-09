package com.fixforward.ai.validation;

import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import jakarta.validation.Validator;
import org.springframework.stereotype.Component;

/**
 * Validates internal repair-assessment input and structured AI output.
 *
 * Validation failures intentionally use generic messages and do not
 * include customer-provided content or raw model output.
 */
@Component
public class RepairAssessmentResponseValidator {

    private final Validator beanValidator;

    public RepairAssessmentResponseValidator(Validator beanValidator) {
        this.beanValidator = beanValidator;
    }

    public void validateRequest(RepairAssessmentRequest request) {
        if (request == null) {
            throw new IllegalArgumentException(
                    "Repair assessment request must not be null.");
        }

        if (!beanValidator.validate(request).isEmpty()) {
            throw new IllegalArgumentException(
                    "Repair assessment request failed validation.");
        }
    }

    public void validateFields(RepairAssessmentFields fields) {
        if (fields == null) {
            throw new IllegalArgumentException(
                    "Repair assessment output must not be null.");
        }

        if (!beanValidator.validate(fields).isEmpty()) {
            throw new IllegalArgumentException(
                    "Repair assessment output failed schema or field validation.");
        }
    }

    public void validateResponse(RepairAssessmentResponse response) {
        if (response == null) {
            throw new IllegalArgumentException(
                    "Repair assessment response must not be null.");
        }

        if (!beanValidator.validate(response).isEmpty()) {
            throw new IllegalArgumentException(
                    "Repair assessment response failed validation.");
        }

        if ("2".equals(response.schemaVersion())) {
            RepairAssessmentFields fields = response.assessment();
            if (fields.faultCategory() == null || fields.faultCategory().isBlank()
                    || fields.requiredSkills() == null || fields.requiredSkills().isEmpty()) {
                throw new IllegalArgumentException(
                        "Version 2 repair assessment requires fault category and required skills.");
            }
        }
    }
}