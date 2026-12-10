package com.fixforward.ai.validation;

import com.fixforward.ai.dto.LifecycleExplanationRequest;
import com.fixforward.ai.dto.LifecycleExplanationResponse;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Ensures AI returns narratives only and covers each deterministic option exactly once. */
@Component
public class LifecycleExplanationResponseValidator {
    private static final Pattern NUMERIC_OR_CURRENCY = Pattern.compile("[0-9$€£₹%]");

    public void validate(LifecycleExplanationResponse response, LifecycleExplanationRequest request) {
        if (response == null || request == null || blank(response.summary())
                || response.optionExplanations() == null || response.limitations() == null) {
            throw new InvalidLifecycleExplanationException("Lifecycle explanation response is incomplete.");
        }
        if (containsNumericOrCurrency(response.summary())) {
            throw new InvalidLifecycleExplanationException("Lifecycle explanation must not restate or alter numeric results.");
        }

        Set<String> expected = new HashSet<>();
        request.options().forEach(option -> expected.add(option.type()));
        Set<String> actual = new HashSet<>();
        for (LifecycleExplanationResponse.OptionExplanation item : response.optionExplanations()) {
            if (item == null || blank(item.type()) || blank(item.explanation())
                    || containsNumericOrCurrency(item.explanation()) || !actual.add(item.type())) {
                throw new InvalidLifecycleExplanationException("Lifecycle option explanations are invalid.");
            }
        }
        if (!actual.equals(expected)) {
            throw new InvalidLifecycleExplanationException("Lifecycle explanation must cover the supplied options exactly once.");
        }
        for (String limitation : response.limitations()) {
            if (blank(limitation) || containsNumericOrCurrency(limitation)) {
                throw new InvalidLifecycleExplanationException("Lifecycle limitations must be narrative-only.");
            }
        }
    }

    private boolean containsNumericOrCurrency(String value) {
        return value != null && NUMERIC_OR_CURRENCY.matcher(value).find();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
