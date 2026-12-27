package io.github.bagpiper1458.cryptoflow.security;

import java.io.ByteArrayInputStream;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.DelegatingServletInputStream;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

import static io.github.bagpiper1458.cryptoflow.security.JobRateLimiter.Route.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JobRequestFilterTest {

    private static final String MATRIX = "/api/v1/jobs/matrix";
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final JobRateLimiter limiter = new JobRateLimiter(() -> 0, 1);
    private final JobRequestFilter filter = new JobRequestFilter(limiter, mapper);
    private final JobGlobalRateLimitFilter global = new JobGlobalRateLimitFilter(limiter, mapper);
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final FilterChain chain = mock(FilterChain.class);

    private MockHttpServletRequest submission() {
        var request = new MockHttpServletRequest("POST", MATRIX);
        request.setContentType("application/json");
        var jwt = Jwt.withTokenValue(UUID.randomUUID().toString()).header("typ", "JWT").subject("1").build();
        request.setUserPrincipal(new JwtAuthenticationToken(jwt, List.of()));
        return request;
    }

    private void rejected(int status, String code) throws Exception {
        assertEquals(status, response.getStatus());
        assertEquals("no-store", response.getHeader("Cache-Control"));
        assertEquals(code, mapper.readTree(response.getContentAsByteArray()).get("code").asString());
        verifyNoInteractions(chain);
    }

    @ParameterizedTest
    @CsvSource({"POST,/api/v1/crypto/encrypt", "POST,/api/v1/auth/login", "GET,/api/v1/jobs/matrix",
        "GET,/api/v1/jobs/", "PUT,/api/v1/jobs/matrix", "GET,/api/v1/jobs/id/extra",
        "HEAD,/api/v1/jobs/id", "GET,/api/v1/jobs/id/", "POST,/api/v1/jobs/matrix/"})
    void bypassesNonJobRoutes(String method, String path) throws Exception {
        var request = new MockHttpServletRequest(method, path);
        assertNull(JobRequestFilter.route(request));
        global.doFilter(request, response, (req, res) -> filter.doFilter(req, res, chain));
        verify(chain).doFilter(request, response);
        assertNull(response.getHeader("Cache-Control"));
    }

    @Test
    void matchesOnlyInitialDispatchAndRecognizesInvalidUuidAsPolling() {
        var request = submission();
        assertEquals(SUBMIT, JobRequestFilter.route(request));
        assertEquals(POLL, JobRequestFilter.route(new MockHttpServletRequest("GET", "/api/v1/jobs")));
        assertEquals(POLL, JobRequestFilter.route(new MockHttpServletRequest("GET", "/api/v1/jobs/bad")));
        request.setDispatcherType(DispatcherType.ERROR);
        assertNull(JobRequestFilter.route(request));
        request.setDispatcherType(DispatcherType.ASYNC);
        assertNull(JobRequestFilter.route(request));
    }

    @Test
    void rejectsQueryBeforeTouchingFormParametersOrBody() throws Exception {
        var request = spy(submission());
        request.setQueryString("ownerId=2");
        request.setContentType("multipart/form-data");
        filter.doFilter(request, response, chain);
        rejected(400, "VALIDATION_FAILED");
        verify(request, never()).getParameterMap();
        verify(request, never()).getParameterNames();
        verify(request, never()).getParameter(anyString());
        verify(request, never()).getParts();
        verify(request, never()).getInputStream();
    }

    @ParameterizedTest
    @CsvSource({"-1,1", "0,1", "4096,0"})
    void inspectsAtMostOneByteForNonemptyListings(long declared, int reads) throws Exception {
        var request = spy(new MockHttpServletRequest("GET", "/api/v1/jobs"));
        request.setUserPrincipal(submission().getUserPrincipal());
        var bytes = new ByteArrayInputStream(new byte[4096]);
        doReturn(declared).when(request).getContentLengthLong();
        doReturn(new DelegatingServletInputStream(bytes)).when(request).getInputStream();
        filter.doFilter(request, response, chain);
        rejected(400, "VALIDATION_FAILED");
        assertEquals(4096 - reads, bytes.available());
        verify(request, never()).getParameterMap();
        verify(request, never()).getParts();
    }

    @ParameterizedTest
    @CsvSource({"-1,1", "0,1", "4096,0"})
    void cancellationReadsAtMostOneByteWithoutParsingParameters(long length, int reads) throws Exception {
        var request = spy(new MockHttpServletRequest("POST", "/api/v1/jobs/bad/cancel"));
        request.setUserPrincipal(submission().getUserPrincipal());
        assertEquals(SUBMIT, JobRequestFilter.route(request));
        var bytes = new ByteArrayInputStream(new byte[4096]);
        doReturn(length).when(request).getContentLengthLong();
        doReturn(new DelegatingServletInputStream(bytes)).when(request).getInputStream();
        filter.doFilter(request, response, chain);
        rejected(400, "VALIDATION_FAILED");
        assertEquals(4096 - reads, bytes.available());
        verify(request, times(reads)).getInputStream();
        verify(request, never()).getParameterMap();
        verify(request, never()).getParameterNames();
        verify(request, never()).getParts();
        assertNull(request.getAttribute(JobRequestFilter.CANCEL_VALIDATED));
        assertNull(request.getAttribute(JobRequestFilter.BODY));
    }

    @Test
    void cancellationUsesOnlyItsOwnValidationMarkerAndRejectsEvenAnEmptyQuery() throws Exception {
        var request = spy(new MockHttpServletRequest("POST", "/api/v1/jobs/" + UUID.randomUUID() + "/cancel"));
        request.setUserPrincipal(submission().getUserPrincipal());
        request.setQueryString("");
        filter.doFilter(request, response, chain);
        rejected(400, "VALIDATION_FAILED");
        verify(request, never()).getInputStream();
        request.setQueryString(null);
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        verify(chain).doFilter(eq(request), any());
        assertEquals(Boolean.TRUE, request.getAttribute(JobRequestFilter.CANCEL_VALIDATED));
        assertNull(request.getAttribute(JobRequestFilter.BODY));
        assertNull(request.getAttribute(JobRequestFilter.LIST_QUERY));
    }

    @Test
    void rejectsOversizedDeclaredBodyWithoutReading() throws Exception {
        var request = spy(submission());
        doReturn(4097L).when(request).getContentLengthLong();
        filter.doFilter(request, response, chain);
        rejected(413, "JOB_REQUEST_TOO_LARGE");
        verify(request, never()).getInputStream();
    }

    @ParameterizedTest
    @CsvSource({"4095,-1", "4096,-1", "4097,-1", "8000,1"})
    void readsAtMostOneByteBeyondTheLimit(int size, long declared) throws Exception {
        var request = spy(submission());
        var bytes = new ByteArrayInputStream(new byte[size]);
        doReturn(declared).when(request).getContentLengthLong();
        doReturn(new DelegatingServletInputStream(bytes)).when(request).getInputStream();
        filter.doFilter(request, response, chain);
        assertEquals(Math.max(0, size - 4097), bytes.available());
        if (size > 4096) {
            rejected(413, "JOB_REQUEST_TOO_LARGE");
            assertNull(request.getAttribute(JobRequestFilter.BODY));
        } else {
            verify(chain).doFilter(request, response);
            assertEquals(size, ((byte[]) request.getAttribute(JobRequestFilter.BODY)).length);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/xml", "application/json; charset=ISO-8859-1",
        "application/json; charset=UTF-8;charset=UTF-8", "application/json,application/json",
        "application/json; boundary=x", "application/problem+json", "multipart/form-data"})
    void rejectsUnsupportedOrAmbiguousType(String type) throws Exception {
        var request = spy(submission());
        doReturn(Collections.enumeration(List.of(type))).when(request).getHeaders("Content-Type");
        filter.doFilter(request, response, chain);
        rejected(415, "JOB_UNSUPPORTED_MEDIA_TYPE");
        verify(request, never()).getInputStream();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Content-Type", "Content-Encoding"})
    void rejectsRepeatedHeadersEvenWhenIdentical(String name) throws Exception {
        var request = spy(submission());
        String value = name.equals("Content-Type") ? "application/json" : "identity";
        doReturn(Collections.enumeration(List.of(value, value))).when(request).getHeaders(name);
        filter.doFilter(request, response, chain);
        rejected(415, "JOB_UNSUPPORTED_MEDIA_TYPE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"gzip", "br", "deflate", "identity,gzip", "identity,identity", ""})
    void rejectsEncodings(String encoding) throws Exception {
        var request = submission();
        request.addHeader("Content-Encoding", encoding);
        filter.doFilter(request, response, chain);
        rejected(415, "JOB_UNSUPPORTED_MEDIA_TYPE");
    }

    @Test
    void globalLimitStopsBeforeAuthenticationAndDoesNotExtendOnDenial() throws Exception {
        AtomicInteger next = new AtomicInteger();
        for (int i = 0; i < 120; i++) {
            global.doFilter(new MockHttpServletRequest("POST", MATRIX), new MockHttpServletResponse(),
                (req, res) -> next.incrementAndGet());
        }
        assertEquals(120, next.get());
        global.doFilter(submission(), response, chain);
        rejected(429, "JOB_RATE_LIMIT_EXCEEDED");
        assertEquals("60", response.getHeader("Retry-After"));
    }

    @Test
    void malformedAttemptsCountAgainstOwnerBeforeInputHandling() throws Exception {
        for (int i = 0; i < 10; i++) {
            var request = submission();
            request.setQueryString("id=1");
            filter.doFilter(request, new MockHttpServletResponse(), chain);
        }
        var next = spy(submission());
        filter.doFilter(next, response, chain);
        rejected(429, "JOB_RATE_LIMIT_EXCEEDED");
        assertEquals("60", response.getHeader("Retry-After"));
        verify(next, never()).getInputStream();
    }

    @Test
    void noFreeOwnerSlotFailsClosed() throws Exception {
        limiter.user(POLL, 2);
        filter.doFilter(submission(), response, chain);
        rejected(503, "JOB_SERVICE_UNAVAILABLE");
    }

    @Test
    void unexpectedFilterFailureHasSafeResponse() throws Exception {
        global.doFilter(submission(), response, (req, res) -> {
            throw new IllegalStateException("internal detail");
        });
        rejected(500, "JOB_OPERATION_FAILED");
        assertFalse(response.getContentAsString().contains("internal detail"));
    }
}
