package io.github.bagpiper1458.cryptoflow.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpHeaders;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import static io.github.bagpiper1458.cryptoflow.exception.JobApiError.JOB_OPERATION_FAILED;
import static io.github.bagpiper1458.cryptoflow.exception.JobApiError.JOB_RATE_LIMIT_EXCEEDED;

/** Charge an attempt before bearer authentication and the user existence query. */
public final class JobGlobalRateLimitFilter extends OncePerRequestFilter {

    private final JobRateLimiter limiter;
    private final JsonMapper mapper;

    public JobGlobalRateLimitFilter(JobRateLimiter limiter, JsonMapper mapper) {
        this.limiter = limiter;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws IOException, ServletException {
        var route = JobRequestFilter.route(request);
        if (route == null) {
            chain.doFilter(request, response);
            return;
        }
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        try {
            var admission = limiter.global(route);
            if (admission.decision() == JobRateLimiter.Decision.LIMITED) {
                response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(admission.retryAfterSeconds()));
                JOB_RATE_LIMIT_EXCEEDED.write(response, mapper);
                return;
            }
            chain.doFilter(request, response);
        } catch (AuthenticationException | AccessDeniedException security) {
            throw security;
        } catch (RuntimeException | ServletException failure) {
            if (response.isCommitted()) {
                throw failure;
            }
            response.resetBuffer();
            JOB_OPERATION_FAILED.write(response, mapper);
        }
    }
}
