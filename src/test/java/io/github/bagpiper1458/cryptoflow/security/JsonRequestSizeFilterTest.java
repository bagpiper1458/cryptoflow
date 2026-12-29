package io.github.bagpiper1458.cryptoflow.security;

import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.DelegatingServletInputStream;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class JsonRequestSizeFilterTest {

    private static final String LOGIN = "/api/v1/auth/login";
    private static final String ENCRYPT = "/api/v1/crypto/encrypt";
    private final JsonMapper mapper = JsonMapper.builder().build();
    private final JsonRequestSizeFilter filter = new JsonRequestSizeFilter(mapper);
    private final MockHttpServletResponse response = new MockHttpServletResponse();
    private final FilterChain chain = mock(FilterChain.class);

    private MockHttpServletRequest request(String path, long declared) {
        var request = spy(new MockHttpServletRequest("POST", path));
        request.setContentType("application/json");
        doReturn(declared).when(request).getContentLengthLong();
        return request;
    }

    private void reject(MockHttpServletRequest request, int expected) throws Exception {
        filter.doFilter(request, response, chain);
        verifyNoInteractions(chain);
        assertEquals(expected, response.getStatus());
        assertEquals("application/json", response.getContentType());
        assertEquals("no-store", response.getHeader("Cache-Control"));
        for (String header : List.of("Retry-After", "Location", "WWW-Authenticate")) {
            assertFalse(response.containsHeader(header));
        }
        var error = mapper.readTree(response.getContentAsByteArray());
        assertEquals(2, error.size());
        assertEquals(expected == 413 ? "REQUEST_TOO_LARGE" : "UNSUPPORTED_REQUEST_MEDIA_TYPE",
            error.get("code").asString());
        assertEquals(expected == 413 ? "The request body exceeds the allowed size."
            : "Unsupported request media type or encoding.", error.get("message").asString());
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/auth/register,4096", "/api/v1/auth/login,4096",
        "/api/v1/crypto/encrypt,393216", "/api/v1/crypto/decrypt,393216"})
    void acceptsExactLimitAndRejectsFirstExcessByte(String path, int limit) throws Exception {
        byte[] body = new byte[limit];
        for (int i = 0; i < body.length; i++) {
            body[i] = (byte) i;
        }
        var exact = request(path, limit);
        exact.setContent(body);
        var calls = new AtomicInteger();
        filter.doFilter(exact, response, (req, res) -> {
            calls.incrementAndGet();
            assertInstanceOf(BoundedJsonRequest.class, req);
            assertEquals(limit, req.getContentLengthLong());
            assertArrayEquals(body, req.getInputStream().readAllBytes());
        });
        assertEquals(1, calls.get());

        var oversized = request(path, -1);
        oversized.setContent(Arrays.copyOf(body, limit + 1));
        reject(oversized, 413);
    }

    @ParameterizedTest
    @CsvSource({"GET,/api/v1/auth/login", "PUT,/api/v1/auth/register", "DELETE,/api/v1/crypto/encrypt",
        "GET,/api/v1/crypto/decrypt", "POST,/api/v1/auth/login/", "POST,/api/v1/auth/loginExtra",
        "POST,/api/v1/crypto/encrypt/more", "POST,/api/v1/jobs/matrix", "POST,/api/v1/jobs/id/cancel",
        "GET,/api/v1/jobs", "GET,/api/v1/jobs/id", "GET,/api/v1/status"})
    void bypassesNonTargetsWithoutOpeningBody(String method, String path) throws Exception {
        var request = request(path, Long.MAX_VALUE);
        request.setMethod(method);
        request.setContentType("text/plain");
        filter.doFilter(request, response, chain);
        verify(chain).doFilter(request, response);
        verify(request, never()).getInputStream();
    }

    @ParameterizedTest
    @EnumSource(value = DispatcherType.class, names = "REQUEST", mode = EnumSource.Mode.EXCLUDE)
    void bypassesSecondaryDispatch(DispatcherType dispatch) throws Exception {
        var request = request(LOGIN, 4097);
        request.setDispatcherType(dispatch);
        filter.doFilter(request, response, chain);
        verify(chain).doFilter(request, response);
        verify(request, never()).getInputStream();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/auth/login", "/api/v1/auth/%6Cogin", "/api/v1/auth/register"})
    void matchesContextRelativeAndDecodedSegments(String path) throws Exception {
        var request = request("/workspace" + path, 4097);
        request.setContextPath("/workspace");
        request.setServletPath(path);
        reject(request, 413);
        verify(request, never()).getInputStream();
    }

    @ParameterizedTest
    @CsvSource({"/api/v1/auth/register,4097", "/api/v1/crypto/decrypt,393217",
        "/api/v1/auth/login,9223372036854775807", "/api/v1/crypto/encrypt,9223372036854775807"})
    void rejectsDeclaredOverflowWithoutOpeningStream(String path, long declared) throws Exception {
        var request = request(path, declared);
        doThrow(new AssertionError("Unexpected read")).when(request).getInputStream();
        reject(request, 413);
        verify(request, never()).getInputStream();
    }

    // Artificial lengths exercise the servlet boundary, not Tomcat's HTTP framing.
    @ParameterizedTest
    @CsvSource({"/api/v1/auth/login,4096,-1", "/api/v1/auth/login,4096,1",
        "/api/v1/crypto/encrypt,393216,-1", "/api/v1/crypto/encrypt,393216,0"})
    void fragmentedReadStopsAtFirstExcessByte(String path, int limit, long declared) throws Exception {
        var request = request(path, declared);
        var bytes = new ByteArrayInputStream(new byte[limit + 100]);
        var reads = new AtomicInteger();
        var input = new DelegatingServletInputStream(bytes) {
            @Override
            public int read(byte[] buffer, int offset, int length) {
                reads.incrementAndGet();
                return bytes.read(buffer, offset, Math.min(127, length));
            }
        };
        doReturn(input).when(request).getInputStream();
        reject(request, 413);
        assertTrue(reads.get() > 1);
        assertEquals(99, bytes.available());
    }

    @Test
    void preservesUnspecifiedLengthAndEmptyBody() throws Exception {
        var request = request(LOGIN, -1);
        request.setContent(new byte[0]);
        var calls = new AtomicInteger();
        filter.doFilter(request, response, (req, res) -> {
            calls.incrementAndGet();
            assertEquals(-1, req.getContentLengthLong());
            assertTrue(req.getInputStream().isFinished());
            assertEquals(-1, req.getInputStream().read());
        });
        assertEquals(1, calls.get());
    }

    @Test
    void exposesOneSynchronousStreamAndNoReader() throws Exception {
        var wrapped = new BoundedJsonRequest(request(LOGIN, 3), new byte[] {1, 2, 3});
        var stream = wrapped.getInputStream();
        assertTrue(stream.isReady());
        assertFalse(stream.isFinished());
        assertEquals(1, stream.read());
        assertSame(stream, wrapped.getInputStream());
        assertThrows(IllegalStateException.class, wrapped::getReader);
        assertThrows(IllegalStateException.class, () -> stream.setReadListener(mock(ReadListener.class)));
        assertEquals(2, stream.available());
        assertArrayEquals(new byte[] {2, 3}, stream.readAllBytes());
        assertTrue(stream.isFinished());
        assertFalse(stream.isReady());
        assertEquals(-1, stream.read());
        assertEquals(-1, stream.read(new byte[1]));
    }

    @Test
    void honorsReaderEncodingAndExcludesStream() throws Exception {
        var request = request(LOGIN, -1);
        request.setCharacterEncoding("UTF-16LE");
        var wrapped = new BoundedJsonRequest(request, "A\u03A9".getBytes(StandardCharsets.UTF_16LE));
        var reader = wrapped.getReader();
        assertEquals('A', reader.read());
        assertSame(reader, wrapped.getReader());
        assertEquals('\u03A9', reader.read());
        assertEquals(-1, reader.read());
        assertThrows(IllegalStateException.class, wrapped::getInputStream);
    }

    @Test
    void usesServletReaderFallbackWhenEncodingIsAbsent() throws Exception {
        var wrapped = new BoundedJsonRequest(new MockHttpServletRequest(), new byte[] {(byte) 0xe9});
        assertEquals(0xe9, wrapped.getReader().read());
    }

    @ParameterizedTest
    @ValueSource(strings = {"gzip", "br", "deflate", "identity, gzip", "gzip,identity", "", "identity;q=1",
        "identity,identity", "\u0131dentity"})
    void rejectsUnsupportedOrAmbiguousEncodingBeforeLength(String value) throws Exception {
        var request = request(LOGIN, 4097);
        request.addHeader("Content-Encoding", value);
        reject(request, 415);
        verify(request, never()).getInputStream();
    }

    @Test
    void rejectsMultipleEncodingHeaders() throws Exception {
        var request = request(ENCRYPT, -1);
        request.addHeader("Content-Encoding", "identity");
        request.addHeader("Content-Encoding", "gzip");
        reject(request, 415);
        verify(request, never()).getInputStream();
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/xml", "application/x-www-form-urlencoded",
        "multipart/form-data; boundary=example"})
    void rejectsUnsupportedTypesWithoutFormParsing(String type) throws Exception {
        var request = request(ENCRYPT, 393217);
        request.setContentType(type);
        reject(request, 415);
        verify(request, never()).getInputStream();
        verify(request, never()).getParameterMap();
        verify(request, never()).getParts();
    }

    @ParameterizedTest
    @ValueSource(strings = {"application/json", "APPLICATION/JSON; charset=UTF-16LE",
        "application/json; charset=\"utf-8\"", "application/json; charset=UTF-32; profile=example"})
    void preservesMediaParametersAndRawBytes(String type) throws Exception {
        var request = request(ENCRYPT, -1);
        request.setContentType(type);
        request.addHeader("Content-Encoding", " IdEnTiTy ");
        byte[] body = {(byte) 0xff, (byte) 0xfe, 0, 0, 123, 0, 0, 0, 125, 0, 0, 0};
        request.setContent(body);
        var calls = new AtomicInteger();
        filter.doFilter(request, response, (req, res) -> {
            calls.incrementAndGet();
            assertEquals(request.getContentType(), req.getContentType());
            assertEquals(" IdEnTiTy ", ((HttpServletRequest) req).getHeader("Content-Encoding"));
            assertArrayEquals(body, req.getInputStream().readAllBytes());
        });
        assertEquals(1, calls.get());
    }

    @Test
    void propagatesReadFailureWithoutDispatch() throws Exception {
        var request = request(LOGIN, -1);
        var failure = new IOException("Controlled read failure");
        var input = new DelegatingServletInputStream(new ByteArrayInputStream(new byte[1])) {
            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                throw failure;
            }
        };
        doReturn(input).when(request).getInputStream();
        assertSame(failure, assertThrows(IOException.class, () -> filter.doFilter(request, response, chain)));
        verifyNoInteractions(chain);
        assertEquals(200, response.getStatus());
    }

    @Test
    void prematureEofDoesNotDispatchOrReportOverflow() {
        var request = request(LOGIN, 5);
        request.setContent(new byte[] {1, 2});
        assertThrows(EOFException.class, () -> filter.doFilter(request, response, chain));
        verifyNoInteractions(chain);
        assertEquals(200, response.getStatus());
    }

    @Test
    void propagatesDownstreamFailureUnchanged() throws Exception {
        var request = request(LOGIN, 0);
        var failure = new ServletException("Controlled downstream failure");
        doThrow(failure).when(chain).doFilter(any(), same(response));
        assertSame(failure, assertThrows(ServletException.class, () -> filter.doFilter(request, response, chain)));
        verify(chain).doFilter(any(BoundedJsonRequest.class), same(response));
    }

    @Test
    void neverWritesSecondResponse() throws Exception {
        response.setStatus(400);
        response.flushBuffer();
        filter.doFilter(request(LOGIN, 4097), response, chain);
        verifyNoInteractions(chain);
        assertEquals(400, response.getStatus());
        assertEquals(0, response.getContentAsByteArray().length);
    }

    @Test
    void concurrentRequestsKeepIndependentBuffersAndCursors() throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        try {
            var first = pool.submit(() -> readAcrossGate(LOGIN, 11, entered, release));
            var second = pool.submit(() -> readAcrossGate(ENCRYPT, 22, entered, release));
            assertTrue(entered.await(10, TimeUnit.SECONDS));
            release.countDown();
            assertEquals(11, first.get(10, TimeUnit.SECONDS));
            assertEquals(22, second.get(10, TimeUnit.SECONDS));
        } finally {
            release.countDown();
            pool.shutdownNow();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        }
    }

    private int readAcrossGate(String path, int value, CountDownLatch entered, CountDownLatch release)
            throws Exception {
        var request = new MockHttpServletRequest("POST", path);
        request.setContentType("application/json");
        request.setContent(new byte[] {0, (byte) value});
        var result = new AtomicInteger();
        filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
            assertEquals(0, req.getInputStream().read());
            entered.countDown();
            try {
                assertTrue(release.await(10, TimeUnit.SECONDS));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new ServletException(interrupted);
            }
            result.set(req.getInputStream().read());
            assertTrue(req.getInputStream().isFinished());
        });
        return result.get();
    }
}
