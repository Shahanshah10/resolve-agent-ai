package com.shah.codeagent.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiBasicAuthenticationEntryPointTest {

    private final ApiBasicAuthenticationEntryPoint entryPoint = new ApiBasicAuthenticationEntryPoint();

    @Test
    void doesNotSendBasicChallengeForDashboardRequests() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Requested-With", "XMLHttpRequest");
        MockHttpServletResponse response = new MockHttpServletResponse();

        entryPoint.commence(request, response, new BadCredentialsException("Unauthenticated"));

        assertEquals(401, response.getStatus());
        assertNull(response.getHeader("WWW-Authenticate"));
    }

    @Test
    void preservesBasicChallengeForOtherClients() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        entryPoint.commence(request, response, new BadCredentialsException("Unauthenticated"));

        assertEquals(401, response.getStatus());
        assertTrue(response.getHeader("WWW-Authenticate").startsWith("Basic realm=\"CodeAgent AI\""));
    }
}
