package com.fixforward.ai.service;

/** Indicates that model output failed the AI Service's own response validator. */
public class InvalidAiExtractionResponseException extends RuntimeException {
    public InvalidAiExtractionResponseException(String message, Throwable cause) {
        super(message, cause);
    }
}
