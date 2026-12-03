package com.fixforward.ai.domain.enums;

/**
 * Identifies the origin or function of a conversation message.
 *
 * TOOL is reserved for tool responses in later AI capabilities.
 */
public enum ConversationMessageRole {
    SYSTEM,
    USER,
    ASSISTANT,
    TOOL
}