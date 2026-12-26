package io.github.bagpiper1458.cryptoflow.security;

import java.io.IOException;
import java.util.regex.Pattern;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.security.JobRateLimiter.Route;

import static io.github.bagpiper1458.cryptoflow.exception.JobApiError.*;

/** Runs only after authorization. No servlet form or multipart parameter access. */
public final class JobRequestFilter extends OncePerRequestFilter {

    public static final String BODY = "cryptoflow.jobs.boundedBody";
    private static final int MAX_BYTES = 4096;
    private static final Pattern JSON = Pattern.compile(
        "(?i)application/json(?:[ \\t]*;[ \\t]*charset[ \\t]*=[ \\t]*(?:utf-8|\"utf-8\"))?");

    private static final PathPatternRequestMatcher.Builder PATH = PathPatternRequestMatcher.withDefaults();
    private static final String MATRIX = "/api/v1/jobs/matrix";
    public static final RequestMatcher SUBMIT = PATH.matcher(HttpMethod.POST, MATRIX);
    public static final RequestMatcher POLL = new AndRequestMatcher(
        PATH.matcher(HttpMethod.GET, "/api/v1/jobs/{jobId}"),
        new NegatedRequestMatcher(PATH.matcher(MATRIX)));

    private final JobRateLimiter limiter;
    private final JsonMapper mapper;

    public JobRequestFilter(JobRateLimiter limiter, JsonMapper mapper) {
        this.limiter = limiter;
        this.mapper = mapper;
    }

    static Route route(HttpServletRequest request) {
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            return null;
        }
        if (SUBMIT.matches(request)) {
            return Route.SUBMIT;
        }
        return POLL.matches(request) ? Route.POLL : null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {
        Route route = route(request);
        if (route == null) {
            chain.doFilter(request, response);
            return;
        }
        if (!(request.getUserPrincipal() instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
            throw new AccessDeniedException("JWT authentication required");
        }
        long owner = Long.parseLong(jwt.getToken().getSubject());
        var admission = limiter.user(route, owner);
        if (admission.decision() == JobRateLimiter.Decision.FULL) {
            JOB_SERVICE_UNAVAILABLE.write(response, mapper);
            return;
        }
        if (admission.decision() == JobRateLimiter.Decision.LIMITED) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(admission.retryAfterSeconds()));
            JOB_RATE_LIMIT_EXCEEDED.write(response, mapper);
            return;
        }
        if (request.getQueryString() != null) {
            VALIDATION_FAILED.write(response, mapper);
            return;
        }
        if (!supported(request, route)) {
            JOB_UNSUPPORTED_MEDIA_TYPE.write(response, mapper);
            return;
        }
        if (route == Route.SUBMIT) {
            if (request.getContentLengthLong() > MAX_BYTES) {
                JOB_REQUEST_TOO_LARGE.write(response, mapper);
                return;
            }
            byte[] body = request.getInputStream().readNBytes(MAX_BYTES + 1);
            if (body.length > MAX_BYTES) {
                JOB_REQUEST_TOO_LARGE.write(response, mapper);
                return;
            }
            request.setAttribute(BODY, body);
        }
        chain.doFilter(request, response);
    }

    private static boolean supported(HttpServletRequest request, Route route) {
        var encodings = request.getHeaders(HttpHeaders.CONTENT_ENCODING);
        if (encodings.hasMoreElements()
                && (!"identity".equalsIgnoreCase(encodings.nextElement().trim()) || encodings.hasMoreElements())) {
            return false;
        }
        var types = request.getHeaders(HttpHeaders.CONTENT_TYPE);
        if (!types.hasMoreElements()) {
            return route == Route.POLL;
        }
        return JSON.matcher(types.nextElement().trim()).matches() && !types.hasMoreElements();
    }
}
