package com.fixforward.ai.structured;

/**
 * Indicates that the upstream AI provider call failed.
 *
 * The original cause is retained for internal diagnostics, but callers
 * must not persist its message as task error metadata.
 */
public class AiProviderCallException extends RuntimeException {

    public AiProviderCallException(String message, Throwable cause) {
        super(message, cause);
    }
}