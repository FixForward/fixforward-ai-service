package com.fixforward.ai.service;

/** Indicates that a generated repair assessment failed validation. */
public class InvalidRepairAssessmentResponseException extends RuntimeException {

    public InvalidRepairAssessmentResponseException(String message, Throwable cause) {
        super(message, cause);
    }
}