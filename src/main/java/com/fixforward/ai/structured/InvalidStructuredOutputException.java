package com.fixforward.ai.structured;

/**
 * Indicates that an AI response could not be converted into the
 * requested structured response type.
 */
public class InvalidStructuredOutputException extends RuntimeException {

    public InvalidStructuredOutputException(String message, Throwable cause) {
        super(message, cause);
    }

    public InvalidStructuredOutputException(String message) {
        super(message);
    }
}