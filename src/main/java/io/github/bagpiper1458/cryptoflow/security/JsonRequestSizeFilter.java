package io.github.bagpiper1458.cryptoflow.security;

import java.io.EOFException;
import java.io.IOException;
import java.util.regex.Pattern;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;

/** Limits servlet body bytes before MVC binding. The container owns HTTP framing. */
public final class JsonRequestSizeFilter extends OncePerRequestFilter {

    public static final int MAX_AUTH_BODY_BYTES = 4096;
    public static final int MAX_CRYPTO_BODY_BYTES = 384 * 1024;

    private static final Pattern IDENTITY = Pattern.compile("(?i)[ \\t]*identity[ \\t]*");
    private static final PathPatternRequestMatcher.Builder PATH = PathPatternRequestMatcher.withDefaults();
    private static final RequestMatcher AUTH = new OrRequestMatcher(
        PATH.matcher(HttpMethod.POST, "/api/v1/auth/register"),
        PATH.matcher(HttpMethod.POST, "/api/v1/auth/login"));
    private static final RequestMatcher CRYPTO = new OrRequestMatcher(
        PATH.matcher(HttpMethod.POST, "/api/v1/crypto/encrypt"),
        PATH.matcher(HttpMethod.POST, "/api/v1/crypto/decrypt"));

    private static final ApiErrorResponse TOO_LARGE = new ApiErrorResponse(
        "REQUEST_TOO_LARGE", "The request body exceeds the allowed size.");
    private static final ApiErrorResponse UNSUPPORTED = new ApiErrorResponse(
        "UNSUPPORTED_REQUEST_MEDIA_TYPE", "Unsupported request media type or encoding.");

    private final JsonMapper mapper;

    public JsonRequestSizeFilter(JsonMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
            FilterChain chain) throws IOException, ServletException {
        int limit = bodyLimit(request);
        if (limit == 0) {
            chain.doFilter(request, response);
            return;
        }
        if (unsupported(request)) {
            reject(response, 415, UNSUPPORTED);
            return;
        }

        long declared = request.getContentLengthLong();
        if (declared > limit) {
            reject(response, 413, TOO_LARGE);
            return;
        }
        // Probe one extra byte even for unknown or understated lengths.
        byte[] body = request.getInputStream().readNBytes(Math.addExact(limit, 1));
        if (body.length > limit) {
            reject(response, 413, TOO_LARGE);
            return;
        }
        if (body.length < declared) {
            throw new EOFException("Incomplete request body");
        }
        chain.doFilter(new BoundedJsonRequest(request, body), response);
    }

    private static int bodyLimit(HttpServletRequest request) {
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            return 0;
        }
        if (AUTH.matches(request)) {
            return MAX_AUTH_BODY_BYTES;
        }
        return CRYPTO.matches(request) ? MAX_CRYPTO_BODY_BYTES : 0;
    }

    private static boolean unsupported(HttpServletRequest request) {
        var encodings = request.getHeaders(HttpHeaders.CONTENT_ENCODING);
        if (encodings.hasMoreElements()
                && (!IDENTITY.matcher(encodings.nextElement()).matches() || encodings.hasMoreElements())) {
            return true;
        }

        String type = request.getContentType();
        if (type == null || type.isBlank()) {
            return false;
        }
        try {
            return !MediaType.APPLICATION_JSON.isCompatibleWith(MediaType.parseMediaType(type));
        } catch (InvalidMediaTypeException invalid) {
            // Leave malformed media parameters and charset diagnostics to MVC.
            return false;
        }
    }

    private void reject(HttpServletResponse response, int status, ApiErrorResponse error) throws IOException {
        if (!response.isCommitted()) {
            response.setStatus(status);
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getOutputStream().write(mapper.writeValueAsBytes(error));
        }
    }
}
