package com.fixforward.ai.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Protects the internal Document Service extraction endpoint with a shared service identity.
 * The customer JWT is deliberately not forwarded to the AI Service.
 */
@Component
public class DocumentServiceTokenFilter extends OncePerRequestFilter {

    public static final String ENDPOINT_PATH = "/api/v1/document-extractions";
    public static final String TOKEN_HEADER = "X-Service-Token";

    private final String expectedToken;

    public DocumentServiceTokenFilter(
            @Value("${fixforward.security.service-token:}") String expectedToken) {
        this.expectedToken = expectedToken == null ? "" : expectedToken;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !ENDPOINT_PATH.equals(request.getServletPath());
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
