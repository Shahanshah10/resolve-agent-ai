package com.shah.codeagent.security.audit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import java.util.List;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class SecurityAuditFilterTest {
    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void auditsMutationsUsingAuthenticatedUserAndPathWithoutQuery() throws Exception {
        SecurityAuditRepository repository = mock(SecurityAuditRepository.class);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("reviewer", "unused", List.of()));
        MockHttpServletRequest request = request("POST", "/api/v1/approvals");
        request.setQueryString("token=secret");
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (req, res) -> ((HttpServletResponse) res).setStatus(201);

        new SecurityAuditFilter(repository).doFilter(request, response, chain);

        assertNotNull(response.getHeader("X-Request-Id"));
        ArgumentCaptorSupport.verifySaved(repository, "reviewer", "POST", "/api/v1/approvals", 201);
    }

    @Test
    void auditsAnonymousFailedReadsButDoesNotAuditSuccessfulSafeMethods() throws Exception {
        SecurityAuditRepository repository = mock(SecurityAuditRepository.class);
        SecurityAuditFilter filter = new SecurityAuditFilter(repository);
        MockHttpServletResponse success = new MockHttpServletResponse();
        filter.doFilter(request("GET", "/api/v1/issues"), success, (req, res) -> {});
        verifyNoInteractions(repository);

        MockHttpServletResponse failure = new MockHttpServletResponse();
        filter.doFilter(request("HEAD", "/api/v1/private"), failure,
                (req, res) -> ((HttpServletResponse) res).setStatus(403));
        ArgumentCaptorSupport.verifySaved(repository, "anonymous", "HEAD", "/api/v1/private", 403);
    }

    @Test
    void auditPersistenceFailureDoesNotMaskTheResponse() throws Exception {
        SecurityAuditRepository repository = mock(SecurityAuditRepository.class);
        when(repository.save(any(SecurityAuditEvent.class))).thenThrow(new IllegalStateException("database down"));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertDoesNotThrow(() -> new SecurityAuditFilter(repository).doFilter(
                request("DELETE", "/api/v1/repositories/1"), response,
                (req, res) -> ((HttpServletResponse) res).setStatus(204)));
        assertEquals(204, response.getStatus());
    }

    private static MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        request.setRemoteAddr("192.0.2.20");
        return request;
    }

    private static final class ArgumentCaptorSupport {
        private static void verifySaved(SecurityAuditRepository repository, String username, String method,
                                        String path, int status) {
            org.mockito.ArgumentCaptor<SecurityAuditEvent> event =
                    org.mockito.ArgumentCaptor.forClass(SecurityAuditEvent.class);
            verify(repository).save(event.capture());
            assertEquals(username, event.getValue().getUsername());
            assertEquals(method, event.getValue().getMethod());
            assertEquals(path, event.getValue().getPath());
            assertEquals(status, event.getValue().getStatus());
        }
    }
}
