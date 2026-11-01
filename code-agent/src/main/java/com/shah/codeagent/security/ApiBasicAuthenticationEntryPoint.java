package com.shah.codeagent.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.authentication.www.BasicAuthenticationEntryPoint;

import java.io.IOException;

public final class ApiBasicAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private static final String AJAX_REQUEST_HEADER = "X-Requested-With";
    private static final String AJAX_REQUEST_VALUE = "XMLHttpRequest";

    private final BasicAuthenticationEntryPoint basicEntryPoint;

    public ApiBasicAuthenticationEntryPoint() {
        basicEntryPoint = new BasicAuthenticationEntryPoint();
        basicEntryPoint.setRealmName("CodeAgent AI");
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException authException) throws IOException {
        if (AJAX_REQUEST_VALUE.equals(request.getHeader(AJAX_REQUEST_HEADER))) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }
        basicEntryPoint.commence(request, response, authException);
    }
}
