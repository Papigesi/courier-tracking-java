package com.startupheroes_experimental.courier_tracking.security.handler;

import com.startupheroes_experimental.courier_tracking.exception.ErrorResponseBody;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
public class SecurityErrorHandler {

    private final JsonMapper jsonMapper;

    private final BearerTokenAuthenticationEntryPoint bearerEntryPoint =
            new BearerTokenAuthenticationEntryPoint();

    private final BearerTokenAccessDeniedHandler bearerDeniedHandler =
            new BearerTokenAccessDeniedHandler();

    public SecurityErrorHandler(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    // JWT authentication failure
    public void handleBearerUnauthorized(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception) throws IOException {

        bearerEntryPoint.commence(request, response, exception);

        HttpStatus status = HttpStatus.valueOf(response.getStatus());

        writeError(
                response,
                status,
                status == HttpStatus.BAD_REQUEST
                        ? "Invalid authentication request"
                        : "Authentication is required or credentials are invalid"
        );
    }

    // Basic authentication failure
    public void handleBasicUnauthorized(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception) throws IOException {

        response.setHeader(
                HttpHeaders.WWW_AUTHENTICATE,
                "Basic realm=\"Courier Tracking\""
        );

        writeError(
                response,
                HttpStatus.UNAUTHORIZED,
                "Authentication is required or credentials are invalid"
        );
    }

    // JWT authorization failure
    public void handleBearerForbidden(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException exception) throws IOException {

        bearerDeniedHandler.handle(request, response, exception);

        writeError(response, HttpStatus.FORBIDDEN, "Access denied");
    }

    // Basic authentication authorization failure
    public void handleForbidden(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException exception) throws IOException {

        writeError(response, HttpStatus.FORBIDDEN, "Access denied");
    }

    private void writeError(
            HttpServletResponse response,
            HttpStatus status,
            String message) throws IOException {

        ErrorResponseBody error = ErrorResponseBody.builder()
                .status(status.value())
                .error(status.getReasonPhrase())
                .message(message)
                .build();

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        jsonMapper.writeValue(response.getOutputStream(), error);
    }
}