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
import io.github.bagpiper1458.cryptoflow.validation.JobListQueryParser;

import static io.github.bagpiper1458.cryptoflow.exception.JobApiError.*;

/** Runs only after authorization. No servlet form or multipart parameter access. */
public final class JobRequestFilter extends OncePerRequestFilter {

    public static final String BODY = "cryptoflow.jobs.boundedBody";
    public static final String LIST_QUERY = "cryptoflow.jobs.listQuery";
    public static final String CANCEL_VALIDATED = "cryptoflow.jobs.cancelValidated";
    private static final int MAX_BYTES = 4096;
    private static final Pattern JSON = Pattern.compile(
        "(?i)application/json(?:[ \\t]*;[ \\t]*charset[ \\t]*=[ \\t]*(?:utf-8|\"utf-8\"))?");

    private static final PathPatternRequestMatcher.Builder PATH = PathPatternRequestMatcher.withDefaults();
    private static final String COLLECTION = "/api/v1/jobs";
    private static final String MATRIX = COLLECTION + "/matrix";
    public static final RequestMatcher SUBMIT = PATH.matcher(HttpMethod.POST, MATRIX);
    private static final Pattern CANCEL_PATH = Pattern.compile(COLLECTION + "/[^/%;]+/cancel");
    public static final RequestMatcher CANCEL = new AndRequestMatcher(
        PATH.matcher(HttpMethod.POST, COLLECTION + "/{jobId}/cancel"),
        request -> CANCEL_PATH.matcher(request.getRequestURI())
            .region(request.getContextPath().length(), request.getRequestURI().length()).matches());
    // Path patterns decode segments. Only authorize the literal collection URI.
    public static final RequestMatcher LIST = new AndRequestMatcher(
        PATH.matcher(HttpMethod.GET, COLLECTION),
        request -> request.getRequestURI().equals(request.getContextPath() + COLLECTION));
    public static final RequestMatcher POLL = new AndRequestMatcher(
        PATH.matcher(HttpMethod.GET, "/api/v1/jobs/{jobId}"),
        new NegatedRequestMatcher(PATH.matcher(MATRIX)));

    private final JobRateLimiter limiter;
    private final JsonMapper mapper;

    public JobRequestFilter(JobRateLimiter limiter, JsonMapper mapper) {
        this.limiter = limiter;
        this.mapper = mapper;
    }

    private enum Endpoint {
        MATRIX_SUBMISSION(Route.SUBMIT), CANCELLATION(Route.SUBMIT), COLLECTION(Route.POLL), DETAIL(Route.POLL);

        final Route budget;

        Endpoint(Route budget) {
            this.budget = budget;
        }
    }

    private static Endpoint endpoint(HttpServletRequest request) {
        if (request.getDispatcherType() != DispatcherType.REQUEST) {
            return null;
        }
        if (SUBMIT.matches(request)) {
            return Endpoint.MATRIX_SUBMISSION;
        }
        if (CANCEL.matches(request)) {
            return Endpoint.CANCELLATION;
        }
        if (LIST.matches(request)) {
            return Endpoint.COLLECTION;
        }
        return POLL.matches(request) ? Endpoint.DETAIL : null;
    }

    static Route route(HttpServletRequest request) {
        Endpoint endpoint = endpoint(request);
        return endpoint == null ? null : endpoint.budget;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {
        Endpoint endpoint = endpoint(request);
        if (endpoint == null) {
            chain.doFilter(request, response);
            return;
        }
        if (!(request.getUserPrincipal() instanceof JwtAuthenticationToken jwt) || !jwt.isAuthenticated()) {
            throw new AccessDeniedException("JWT authentication required");
        }
        long owner = Long.parseLong(jwt.getToken().getSubject());
        var admission = limiter.user(endpoint.budget, owner);
        if (admission.decision() == JobRateLimiter.Decision.FULL) {
            JOB_SERVICE_UNAVAILABLE.write(response, mapper);
            return;
        }
        if (admission.decision() == JobRateLimiter.Decision.LIMITED) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(admission.retryAfterSeconds()));
            JOB_RATE_LIMIT_EXCEEDED.write(response, mapper);
            return;
        }
        if (endpoint == Endpoint.COLLECTION) {
            try {
                request.setAttribute(LIST_QUERY, JobListQueryParser.parse(request.getQueryString()));
            } catch (IllegalArgumentException invalid) {
                VALIDATION_FAILED.write(response, mapper);
                return;
            }
        } else if (request.getQueryString() != null) {
            VALIDATION_FAILED.write(response, mapper);
            return;
        }
        if (!supported(request, endpoint)) {
            JOB_UNSUPPORTED_MEDIA_TYPE.write(response, mapper);
            return;
        }
        if ((endpoint == Endpoint.COLLECTION || endpoint == Endpoint.CANCELLATION)
                && (request.getContentLengthLong() > 0 || request.getInputStream().read() != -1)) {
            VALIDATION_FAILED.write(response, mapper);
            return;
        }
        if (endpoint == Endpoint.CANCELLATION) {
            request.setAttribute(CANCEL_VALIDATED, Boolean.TRUE);
        } else if (endpoint == Endpoint.MATRIX_SUBMISSION) {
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

    private static boolean supported(HttpServletRequest request, Endpoint endpoint) {
        var encodings = request.getHeaders(HttpHeaders.CONTENT_ENCODING);
        if (encodings.hasMoreElements()
                && (!"identity".equalsIgnoreCase(encodings.nextElement().trim()) || encodings.hasMoreElements())) {
            return false;
        }
        var types = request.getHeaders(HttpHeaders.CONTENT_TYPE);
        if (!types.hasMoreElements()) {
            return endpoint != Endpoint.MATRIX_SUBMISSION;
        }
        return JSON.matcher(types.nextElement().trim()).matches() && !types.hasMoreElements();
    }
}
