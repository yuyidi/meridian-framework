package com.meridian.platform.security.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;

/** Writes the framework's stable JSON body for requests rejected by Spring Security. */
public class SecurityErrorWriter {
    private static final String UNAUTHORIZED_BODY =
            "{\"code\":\"AUTH_1002\",\"message\":\"Authentication required\",\"data\":null,\"traceId\":null}";
    private static final String FORBIDDEN_BODY =
            "{\"code\":\"AUTH_1003\",\"message\":\"Access denied\",\"data\":null,\"traceId\":null}";

    public void writeUnauthorized(HttpServletResponse response) throws IOException {
        write(response, HttpStatus.UNAUTHORIZED, UNAUTHORIZED_BODY);
    }

    public void writeUnauthorized(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authenticationException
    ) throws IOException {
        writeUnauthorized(response);
    }

    public void writeForbidden(HttpServletResponse response) throws IOException {
        write(response, HttpStatus.FORBIDDEN, FORBIDDEN_BODY);
    }

    public void writeForbidden(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException accessDeniedException
    ) throws IOException {
        writeForbidden(response);
    }

    private void write(HttpServletResponse response, HttpStatus status, String body) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/json");
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(body);
    }
}
