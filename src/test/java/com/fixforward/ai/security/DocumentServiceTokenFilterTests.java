package com.fixforward.ai.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockFilterChain;

class DocumentServiceTokenFilterTests {

    private MockHttpServletResponse invoke(String expected, String supplied, String path) throws Exception {
        DocumentServiceTokenFilter filter = new DocumentServiceTokenFilter(expected);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        if (supplied != null) {
            request.addHeader(DocumentServiceTokenFilter.TOKEN_HEADER, supplied);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        if (response.getStatus() == 200 && path.equals(DocumentServiceTokenFilter.ENDPOINT_PATH)) {
            assertNotNull(chain.getRequest(), "valid service token should continue the filter chain");
        }
        return response;
    }

    @Test
    void missingTokenIsRejected() throws Exception {
        assertEquals(401, invoke("shared-token-value-long-enough-for-test", null,
                DocumentServiceTokenFilter.ENDPOINT_PATH).getStatus());
    }

    @Test
    void incorrectTokenIsRejected() throws Exception {
        assertEquals(401, invoke("shared-token-value-long-enough-for-test", "wrong-token",
                DocumentServiceTokenFilter.ENDPOINT_PATH).getStatus());
    }

    @Test
    void exactSharedTokenIsAccepted() throws Exception {
        assertEquals(200, invoke("shared-token-value-long-enough-for-test",
                "shared-token-value-long-enough-for-test", DocumentServiceTokenFilter.ENDPOINT_PATH).getStatus());
    }

    @Test
    void oauth2ModeLeavesDocumentExtractionForScopeAuthorization() throws Exception {
        DocumentServiceTokenFilter filter = new DocumentServiceTokenFilter("", true);
        String path = DocumentServiceTokenFilter.ENDPOINT_PATH;
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        assertNotNull(chain.getRequest(), "OAuth2 resource-server chain should authorize this endpoint");
    }

    @Test
    void missingServerConfigurationFailsClosed() throws Exception {
        assertEquals(503, invoke("", "any-token", DocumentServiceTokenFilter.ENDPOINT_PATH).getStatus());
    }

    @Test
    void lifecycleExplanationEndpointRequiresInternalServiceToken() throws Exception {
        String path = DocumentServiceTokenFilter.LIFECYCLE_EXPLANATION_ENDPOINT_PATH;
        assertEquals(401, invoke("shared-token-value-long-enough-for-test", null, path).getStatus());
        assertEquals(200, invoke("shared-token-value-long-enough-for-test",
                "shared-token-value-long-enough-for-test", path).getStatus());
    }

    @Test
    void unrelatedEndpointsAreNotAffectedByThisFilter() throws Exception {
        assertEquals(200, invoke("shared-token-value-long-enough-for-test", null, "/actuator/health").getStatus());
    }
}
