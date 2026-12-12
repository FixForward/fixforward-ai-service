package com.fixforward.ai.dto;

/** Only approved, non-customer technical knowledge enters the shared RAG corpus. */
public enum KnowledgeSourceType {
    TECHNICAL_MANUAL,
    TROUBLESHOOTING_GUIDE,
    SAFETY_BULLETIN
}
