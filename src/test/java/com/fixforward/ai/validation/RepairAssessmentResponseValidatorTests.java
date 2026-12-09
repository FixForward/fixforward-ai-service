package com.fixforward.ai.validation;

import com.fixforward.ai.dto.PossibleCause;
import com.fixforward.ai.dto.RepairAssessmentFields;
import com.fixforward.ai.dto.RepairAssessmentRequest;
import com.fixforward.ai.dto.RepairAssessmentResponse;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RepairAssessmentResponseValidatorTests {

    private static ValidatorFactory validatorFactory;
    private static Validator beanValidator;

    private RepairAssessmentResponseValidator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        beanValidator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @BeforeEach
    void setUp() {
        validator = new RepairAssessmentResponseValidator(beanValidator);
    }

    @Test
    void acceptsValidRepairAssessmentFields() {
        assertDoesNotThrow(
                () -> validator.validateFields(validFields()));
    }

    @Test
    void rejectsNullAssessmentFields() {
        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateFields(null));
    }

    @Test
    void rejectsUnsupportedUrgency() {
        RepairAssessmentFields invalid = new RepairAssessmentFields(
                "The appliance is not draining.",
                List.of(),
                "CRITICAL",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                new BigDecimal("0.7"),
                "The appliance model is not known.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateFields(invalid));
    }

    @Test
    void rejectsConfidenceAboveOne() {
        RepairAssessmentFields invalid = new RepairAssessmentFields(
                "The appliance is not draining.",
                List.of(),
                "UNKNOWN",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                new BigDecimal("1.01"),
                "Insufficient information was provided.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateFields(invalid));
    }

    @Test
    void rejectsNegativePossibleCauseConfidence() {
        PossibleCause invalidCause = new PossibleCause(
                "A possible drainage obstruction",
                "The customer reports that water remains in the appliance.",
                new BigDecimal("-0.1"));

        RepairAssessmentFields invalid = new RepairAssessmentFields(
                "The appliance is not draining.",
                List.of(invalidCause),
                "UNKNOWN",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                new BigDecimal("0.6"),
                "The actual cause has not been confirmed.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateFields(invalid));
    }

    @Test
    void rejectsNullPossibleCauseWithinList() {
        RepairAssessmentFields invalid = new RepairAssessmentFields(
                "The appliance is not draining.",
                Arrays.asList((PossibleCause) null),
                "UNKNOWN",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                new BigDecimal("0.6"),
                "The actual cause has not been confirmed.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateFields(invalid));
    }

    @Test
    void rejectsBlankFaultSummary() {
        RepairAssessmentFields invalid = new RepairAssessmentFields(
                " ",
                List.of(),
                "UNKNOWN",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                new BigDecimal("0.6"),
                "The actual cause has not been confirmed.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateFields(invalid));
    }

    @Test
    void validatesRequestBeforeProcessing() {
        RepairAssessmentRequest request = new RepairAssessmentRequest(
                UUID.randomUUID(),
                "Washing machine does not drain.",
                "Washing Machine",
                "Example Brand",
                "WM-100",
                List.of("Water remains in the drum."),
                List.of("Restarted the appliance."));

        assertDoesNotThrow(() -> validator.validateRequest(request));
    }

    @Test
    void rejectsBlankReportedIssue() {
        RepairAssessmentRequest invalid = new RepairAssessmentRequest(
                UUID.randomUUID(),
                " ",
                null,
                null,
                null,
                List.of(),
                List.of());

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateRequest(invalid));
    }

    @Test
    void rejectsNullRequest() {
        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateRequest(null));
    }

    @Test
    void validatesVersionedResponseAndNestedFields() {
        RepairAssessmentResponse response = new RepairAssessmentResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "2",
                Instant.parse("2026-12-04T00:00:00Z"),
                validFields());

        assertDoesNotThrow(() -> validator.validateResponse(response));
    }

    @Test
    void rejectsUnsupportedResponseSchemaVersion() {
        RepairAssessmentResponse response = new RepairAssessmentResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "3",
                Instant.parse("2026-12-04T00:00:00Z"),
                validFields());

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateResponse(response));
    }

    @Test
    void rejectsInvalidNestedAssessmentInResponse() {
        RepairAssessmentFields invalid = new RepairAssessmentFields(
                "The appliance is not draining.",
                List.of(),
                "INVALID",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                new BigDecimal("0.6"),
                "The actual cause has not been confirmed.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));

        RepairAssessmentResponse response = new RepairAssessmentResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "2",
                Instant.parse("2026-12-04T00:00:00Z"),
                invalid);

        assertThrows(
                IllegalArgumentException.class,
                () -> validator.validateResponse(response));
    }

    @Test
    void acceptsLegacySchemaOneWithoutMatchingFieldsForHistoricalReads() {
        RepairAssessmentResponse response = new RepairAssessmentResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "1",
                Instant.parse("2026-12-04T00:00:00Z"),
                fieldsWithoutMatchingData());

        assertDoesNotThrow(() -> validator.validateResponse(response));
    }

    @Test
    void rejectsSchemaTwoWithoutMatchingFields() {
        RepairAssessmentResponse response = new RepairAssessmentResponse(
                UUID.randomUUID(),
                UUID.randomUUID(),
                "2",
                Instant.parse("2026-12-04T00:00:00Z"),
                fieldsWithoutMatchingData());

        assertThrows(IllegalArgumentException.class,
                () -> validator.validateResponse(response));
    }

    private RepairAssessmentFields fieldsWithoutMatchingData() {
        return new RepairAssessmentFields(
                "The appliance is not draining water as expected.",
                List.of(),
                "UNKNOWN",
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                new BigDecimal("0.5"),
                "The available information is incomplete.",
                null,
                null);
    }

    private RepairAssessmentFields validFields() {
        return new RepairAssessmentFields(
                "The appliance is not draining water as expected.",
                List.of(new PossibleCause(
                        "A possible obstruction in the drainage path",
                        "Water remaining in the drum may be consistent with restricted drainage.",
                        new BigDecimal("0.55"))),
                "UNKNOWN",
                List.of("Stop using the appliance if unusual noises or leaks occur."),
                List.of("The exact appliance model has not been provided."),
                List.of("Does the appliance display an error code?"),
                List.of("Arrange a qualified inspection if the issue continues."),
                List.of(),
                new BigDecimal("0.65"),
                "The appliance model and inspection findings are not available.",
                "APPLIANCE_DIAGNOSTICS",
                List.of("appliance diagnostics"));
    }
}