package com.fixforward.ai.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Prototype shared-token protection for internal service endpoints.
 * This is local-development authentication, not production OAuth2.
 */
@Component
public class DocumentServiceTokenFilter extends OncePerRequestFilter {

    public static final String ENDPOINT_PATH = "/api/v1/document-extractions";
    public static final String QUOTATION_ANALYSIS_ENDPOINT_PATH = "/api/v1/quotation-analyses";
    public static final String LIFECYCLE_EXPLANATION_ENDPOINT_PATH = "/api/v1/lifecycle-explanations";
    public static final String KNOWLEDGE_DOCUMENTS_ENDPOINT_PATH = "/api/v1/knowledge-documents";
    public static final String KNOWLEDGE_ASSISTANT_ENDPOINT_PATH = "/api/v1/knowledge-assistant/ask";
    public static final String FAULT_DIAGNOSIS_ENDPOINT_PATH = "/api/v1/fault-diagnoses";
    public static final String TOKEN_HEADER = "X-Service-Token";
    private static final Set<String> INTERNAL_ENDPOINTS = Set.of(
            ENDPOINT_PATH,
            QUOTATION_ANALYSIS_ENDPOINT_PATH,
            LIFECYCLE_EXPLANATION_ENDPOINT_PATH,
            KNOWLEDGE_DOCUMENTS_ENDPOINT_PATH,
            KNOWLEDGE_ASSISTANT_ENDPOINT_PATH,
            FAULT_DIAGNOSIS_ENDPOINT_PATH);

    private final String expectedToken;
    private final boolean oauth2Enabled;

    public DocumentServiceTokenFilter(String expectedToken) {
        this(expectedToken, false);
    }

    @Autowired
    public DocumentServiceTokenFilter(
            @Value("${fixforward.security.service-token:}") String expectedToken,
            @Value("${fixforward.security.oauth2.enabled:false}") boolean oauth2Enabled) {
        this.expectedToken = expectedToken == null ? "" : expectedToken;
        this.oauth2Enabled = oauth2Enabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (oauth2Enabled && ENDPOINT_PATH.equals(request.getServletPath())) {
            return true;
        }
        return !INTERNAL_ENDPOINTS.contains(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        if (expectedToken.isBlank()) {
            response.sendError(HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "AI Service internal authentication is not configured.");
            return;
        }

        String suppliedToken = request.getHeader(TOKEN_HEADER);
        if (suppliedToken == null || suppliedToken.isBlank()
                || !MessageDigest.isEqual(
                        expectedToken.getBytes(StandardCharsets.UTF_8),
                        suppliedToken.getBytes(StandardCharsets.UTF_8))) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED,
                    "A valid service identity is required.");
            return;
        }

        filterChain.doFilter(request, response);
    }
}
