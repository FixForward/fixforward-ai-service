package com.fixforward.ai.service;

/** Indicates that a persisted retry is not yet eligible to run. */
public class AssessmentRetryNotDueException extends IllegalStateException {

    public AssessmentRetryNotDueException() {
        super("The assessment retry is not yet due.");
    }
}