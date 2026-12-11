package io.github.bagpiper1458.cryptoflow.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;

import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;

/**
 * Provides consistent JSON responses for authentication
 * and authorization failures.
 */
public class SecurityErrorHandler
        implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final JsonMapper jsonMapper;

    private final BearerTokenAuthenticationEntryPoint delegate =
        new BearerTokenAuthenticationEntryPoint();

    public SecurityErrorHandler(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception)
            throws IOException {

        if (response.isCommitted()) {
            return;
        }

        delegate.commence(request, response, exception);

        String challenge = "Bearer";

        if (exception instanceof
                OAuth2AuthenticationException oauthException) {

            String errorCode =
                oauthException.getError().getErrorCode();

            if ("invalid_token".equals(errorCode)) {
                challenge = "Bearer error=\"invalid_token\"";
            } else if ("invalid_request".equals(errorCode)) {
                challenge = "Bearer error=\"invalid_request\"";
            }
        }

        response.setHeader(
            HttpHeaders.WWW_AUTHENTICATE,
            challenge
        );

        if (response.getStatus()
                == HttpServletResponse.SC_BAD_REQUEST) {

            writeError(
                response,
                "INVALID_AUTHENTICATION_REQUEST",
                "Invalid authentication request."
            );

            return;
        }

        writeError(
            response,
            "UNAUTHORIZED",
            "Authentication is required or the access token is invalid."
        );
    }

    @Override
    public void handle(
            HttpServletRequest request,
            HttpServletResponse response,
            AccessDeniedException exception)
            throws IOException {

        if (response.isCommitted()) {
            return;
        }

        response.setStatus(
            HttpServletResponse.SC_FORBIDDEN
        );

        response.setHeader(
            HttpHeaders.WWW_AUTHENTICATE,
            "Bearer"
        );

        writeError(
            response,
            "FORBIDDEN",
            "Access to this resource is denied."
        );
    }

    private void writeError(
            HttpServletResponse response,
            String code,
            String message)
            throws IOException {

        response.setContentType(
            MediaType.APPLICATION_JSON_VALUE
        );

        response.setCharacterEncoding(
            StandardCharsets.UTF_8.name()
        );

        response.setHeader(
            HttpHeaders.CACHE_CONTROL,
            "no-store"
        );

        ApiErrorResponse error =
            new ApiErrorResponse(code, message);

        response.getWriter().write(
            jsonMapper.writeValueAsString(error)
        );
    }
}