package com.fixforward.ai.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

class AiSecurityConfigTests {

    private final AiSecurityConfig securityConfig = new AiSecurityConfig();

    @Test
    void mapsIdentityRolesWithoutAddingAnAuthorityPrefix() {
        Jwt jwt = Jwt.withTokenValue("customer-token")
                .header("alg", "RS256")
                .subject("customer@example.invalid")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("roles", List.of("ROLE_CUSTOMER"))
                .build();

        JwtAuthenticationConverter converter = securityConfig.aiJwtAuthenticationConverter();

        assertThat(converter.convert(jwt).getAuthorities())
                .extracting("authority")
                .contains("ROLE_CUSTOMER");
    }

    @Test
    void doesNotGrantCustomerAuthorityWhenRoleClaimIsAbsent() {
        Jwt jwt = Jwt.withTokenValue("token-without-role")
                .header("alg", "RS256")
                .subject("service@example.invalid")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();

        JwtAuthenticationConverter converter = securityConfig.aiJwtAuthenticationConverter();

        assertThat(converter.convert(jwt).getAuthorities())
                .extracting("authority")
                .noneMatch(authority -> authority.toString().startsWith("ROLE_"));
    }

    @Test
    void preservesMultipleExplicitRolesWithoutInventingAuthorities() {
        Jwt jwt = Jwt.withTokenValue("multi-role-token")
                .header("alg", "RS256")
                .subject("user@example.invalid")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("roles", List.of("ROLE_PROVIDER", "ROLE_ADMIN"))
                .build();

        JwtAuthenticationConverter converter = securityConfig.aiJwtAuthenticationConverter();

        assertThat(converter.convert(jwt).getAuthorities())
                .extracting("authority")
                .contains("ROLE_PROVIDER", "ROLE_ADMIN");
    }
}
