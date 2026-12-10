package com.fixforward.ai.validation;

import com.fixforward.ai.dto.LifecycleExplanationRequest;
import com.fixforward.ai.dto.LifecycleExplanationResponse;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LifecycleExplanationResponseValidatorTests {
    private final LifecycleExplanationResponseValidator validator = new LifecycleExplanationResponseValidator();

    @Test
    void acceptsCompleteNarrativeForEveryOption() {
        validator.validate(new LifecycleExplanationResponse("The options have different evidence profiles.",
                List.of(new LifecycleExplanationResponse.OptionExplanation("REPAIR", "Repair has sourced evidence.")),
                List.of("Market demand has not been verified."), null), request());
    }

    @Test
    void rejectsNumericValuesInNarrativeFields() {
        var response = new LifecycleExplanationResponse("Repair saves 100 INR.",
                List.of(new LifecycleExplanationResponse.OptionExplanation("REPAIR", "Repair has sourced evidence.")),
                List.of(), null);
        assertThrows(InvalidLifecycleExplanationException.class, () -> validator.validate(response, request()));
    }

    @Test
    void rejectsUnknownOptionType() {
        var response = new LifecycleExplanationResponse("The options have different evidence profiles.",
                List.of(new LifecycleExplanationResponse.OptionExplanation("UNKNOWN", "No evidence.")),
                List.of(), null);
        assertThrows(InvalidLifecycleExplanationException.class, () -> validator.validate(response, request()));
    }

    private LifecycleExplanationRequest request() {
        return new LifecycleExplanationRequest(UUID.randomUUID(), "INR", List.of(
                new LifecycleExplanationRequest.Option("REPAIR", true, "EVALUABLE", 1,
                        new BigDecimal("100.00"), new BigDecimal("1000.00"), "Source-backed calculation.")));
    }
}
