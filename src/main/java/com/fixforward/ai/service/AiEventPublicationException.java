package com.fixforward.ai.service;

/**
 * Describes a controlled event-publication failure.
 *
 * The error code is stable and safe to persist. Broker exception details
 * and message payloads are deliberately excluded from the error code.
 */
public class AiEventPublicationException extends RuntimeException {

    private final String errorCode;

    public AiEventPublicationException(
            String errorCode,
            String message) {
        super(message);

        if (errorCode == null
                || !errorCode.matches("[A-Z0-9_]{1,100}")) {
            throw new IllegalArgumentException(
                    "Publication error code is invalid.");
        }

        this.errorCode = errorCode;
    }

    public AiEventPublicationException(
            String errorCode,
            String message,
            Throwable cause) {
        super(message, cause);

        if (errorCode == null
                || !errorCode.matches("[A-Z0-9_]{1,100}")) {
            throw new IllegalArgumentException(
                    "Publication error code is invalid.");
        }

        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}