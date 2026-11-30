package com.fixforward.ai.service;

/** Safe wrapper for upstream model/provider failures. */
public class AiProviderException extends RuntimeException {
    public AiProviderException(String message, Throwable cause) {
        super(message, cause);
    }
}
