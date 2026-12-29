package io.github.bagpiper1458.cryptoflow.controller;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor;
import io.github.bagpiper1458.cryptoflow.job.JobListQuery;
import io.github.bagpiper1458.cryptoflow.job.JobService;
import io.github.bagpiper1458.cryptoflow.job.JobStatus;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JobRateLimiter;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.BODY;
import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.MATRIX;
import static java.net.http.HttpRequest.BodyPublishers;
import static java.net.http.HttpResponse.BodyHandlers.ofByteArray;
import static java.nio.charset.StandardCharsets.US_ASCII;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never",
    "server.address=127.0.0.1"
})
@Import({MariaDbTestConfiguration.class, JsonRequestHttpIntegrationTest.Observation.class})
@DirtiesContext
class JsonRequestHttpIntegrationTest {

    private static final String REGISTER = "/api/v1/auth/register";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String ENCRYPT = "/api/v1/crypto/encrypt";
    private static final String DECRYPT = "/api/v1/crypto/decrypt";
    private static final String JSON = "application/json; charset=UTF-8";
    private static final String TRACE = "X-Test-Trace";

    // Collect framing and completion only. Never wrap or read the servlet body.
    private static class Frame {
        final CountDownLatch finished = new CountDownLatch(1);
        String length;
        String transfer;
        long declared;
        int status;
        String ioFailure;

        void check(boolean chunked, int bytes) throws InterruptedException {
            assertTrue(finished.await(10, SECONDS));
            if (chunked) {
                assertNull(length);
                assertEquals(-1L, declared);
                assertTrue("chunked".equalsIgnoreCase(transfer));
            } else {
                assertEquals(Integer.toString(bytes), length);
                assertEquals(bytes, declared);
                assertNull(transfer);
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Observation {
        private final ConcurrentHashMap<String, Frame> frames = new ConcurrentHashMap<>();

        @Bean
        FilterRegistrationBean<Filter> framingObserver() {
            var registration = new FilterRegistrationBean<Filter>();
            registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
            registration.addUrlPatterns("/api/v1/*");
            registration.setFilter((request, response, chain) -> {
                var http = (HttpServletRequest) request;
                String id = http.getHeader(TRACE);
                Frame frame = id == null ? null : frames.get(id);
                if (frame == null) {
                    chain.doFilter(request, response);
                    return;
                }
                frame.length = http.getHeader("Content-Length");
                frame.transfer = http.getHeader("Transfer-Encoding");
                frame.declared = http.getContentLengthLong();
                try {
                    chain.doFilter(request, response);
                } catch (IOException failure) {
                    frame.ioFailure = failure.getClass().getSimpleName();
                    throw failure;
                } finally {
                    frame.status = ((HttpServletResponse) response).getStatus();
                    frame.finished.countDown();
                }
            });
            return registration;
        }
    }

    @LocalServerPort private int port;
    @Autowired private Observation observation;
    @Autowired private JsonMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private CryptoOperationRepository operations;
    @MockitoSpyBean private PasswordEncoder encoder;
    @MockitoSpyBean private JwtTokenService tokens;
    @MockitoSpyBean private AesGcmCipher cipher;
    @MockitoSpyBean private JobRateLimiter budgets;
    @MockitoSpyBean private JobService jobs;
    @MockitoSpyBean private BoundedJobExecutor executor;

    private final String owner = "http" + UUID.randomUUID().toString().replace("-", "");
    private final String candidate = owner + "new";
    private final String input = UUID.randomUUID().toString();
    private final byte[] data = UUID.randomUUID().toString().getBytes(UTF_8);
    private final String key = randomKey();
    private HttpClient client;
    private String bearer;
    private long ownerId;

    private static String randomKey() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private void checkDatabase() {
        assertEquals("cryptoflow_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
    }

    @BeforeEach
    void prepare() throws Exception {
        checkDatabase();
        client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();
        assertEquals(201, post(REGISTER, json(new RegisterRequest(owner, input)), null, false).statusCode());
        ownerId = users.findByUsername(owner).orElseThrow().getId();
        bearer = login(owner);
        clearInvocations(encoder, tokens, cipher);
    }

    @AfterEach
    void cleanup() throws Exception {
        try {
            if (client != null) {
                client.shutdown();
                try {
                    assertTrue(client.awaitTermination(Duration.ofSeconds(10)));
                } finally {
                    client.shutdownNow();
                }
            }
        } finally {
            checkDatabase();
            jdbc.update("DELETE FROM crypto_operations WHERE user_id IN "
                + "(SELECT id FROM users WHERE username IN (?, ?))", owner, candidate);
            jdbc.update("DELETE FROM users WHERE username IN (?, ?)", owner, candidate);
        }
    }

    private String base() {
        return "http://127.0.0.1:" + port;
    }

    private byte[] json(Object value) {
        return mapper.writeValueAsBytes(value);
    }

    private static byte[] padded(byte[] compact, int size) {
        assertTrue(compact.length <= size);
        byte[] body = Arrays.copyOf(compact, size);
        Arrays.fill(body, compact.length, size, (byte) ' ');
        assertEquals(size, body.length);
        return body;
    }

    private HttpResponse<byte[]> post(String path, byte[] body, String token, boolean chunked) throws Exception {
        return send(path, body, token, chunked, JSON, null);
    }

    private HttpResponse<byte[]> send(String path, byte[] body, String token, boolean chunked,
                                      String type, String encoding) throws Exception {
        int last = body.length - 1;
        var publisher = chunked ? BodyPublishers.ofByteArrays(List.of(
            Arrays.copyOf(body, last), new byte[]{body[last]})) : BodyPublishers.ofByteArray(body);
        assertEquals(chunked ? -1L : body.length, publisher.contentLength());
        String id = UUID.randomUUID().toString();
        var request = HttpRequest.newBuilder(URI.create(base() + path)).timeout(Duration.ofSeconds(15))
            .header(TRACE, id).header("Content-Type", type).POST(publisher);
        if (token != null) {
            request.header("Authorization", token);
        }
        if (encoding != null) {
            request.header("Content-Encoding", encoding);
        }
        var frame = new Frame();
        observation.frames.put(id, frame);
        try {
            var response = client.send(request.build(), ofByteArray());
            frame.check(chunked, body.length);
            assertNull(frame.ioFailure);
            assertEquals(HttpClient.Version.HTTP_1_1, response.version());
            assertEquals(response.statusCode(), frame.status);
            return response;
        } finally {
            observation.frames.remove(id);
        }
    }

    private String field(HttpResponse<byte[]> response, String name) {
        assertEquals(200, response.statusCode());
        String value = mapper.readTree(response.body()).path(name).asString("");
        assertFalse(value.isBlank());
        return value;
    }

    private String login(String username) throws Exception {
        var response = post(LOGIN, json(new LoginRequest(username, input)), null, false);
        return "Bearer " + field(response, "accessToken");
    }

    private byte[] encryption(byte[] bytes) {
        return json(new EncryptRequest(key, Base64.getEncoder().encodeToString(bytes), ""));
    }

    private byte[] decryption(HttpResponse<byte[]> response) {
        return json(new DecryptRequest(key, field(response, "payloadBase64"), ""));
    }

    private void assertRecovered(HttpResponse<byte[]> response, byte[] expected) {
        assertTrue(Arrays.equals(expected, Base64.getDecoder().decode(field(response, "plaintextBase64"))));
    }

    private void error(HttpResponse<byte[]> response, int status, String code, String message) {
        assertEquals(status, response.statusCode());
        var headers = response.headers();
        assertTrue(MediaType.APPLICATION_JSON.isCompatibleWith(
            MediaType.parseMediaType(headers.firstValue("Content-Type").orElseThrow())));
        assertEquals("no-store", headers.firstValue("Cache-Control").orElseThrow());
        for (String name : List.of("Retry-After", "WWW-Authenticate", "Location")) {
            assertTrue(headers.allValues(name).isEmpty());
        }
        var body = mapper.readTree(response.body());
        assertEquals(2, body.size());
        assertTrue(code.equals(body.path("code").asString("")));
        assertTrue(message.equals(body.path("message").asString("")));
    }

    private void oversized(HttpResponse<byte[]> response) {
        error(response, 413, "REQUEST_TOO_LARGE", "The request body exceeds the allowed size.");
    }

    private static long calls(Object spy, String method) {
        return mockingDetails(spy).getInvocations().stream()
            .filter(call -> call.getMethod().getName().equals(method)).count();
    }

    private void assertNoWork() {
        assertEquals(0, calls(encoder, "encode"));
        assertEquals(0, calls(encoder, "matches"));
        assertEquals(0, calls(tokens, "generateAccessToken"));
        assertEquals(0, calls(cipher, "encrypt"));
        assertEquals(0, calls(cipher, "decrypt"));
        assertFalse(users.existsByUsername(candidate));
    }

    private record Request(String path, byte[] body, String auth, int limit) {}

    private List<Request> requests() throws Exception {
        byte[] encrypt = encryption(data);
        byte[] decrypt = decryption(post(ENCRYPT, encrypt, bearer, false));
        clearInvocations(cipher);
        return List.of(
            new Request(REGISTER, json(new RegisterRequest(candidate, input)), null, 4096),
            new Request(LOGIN, json(new LoginRequest(owner, input)), null, 4096),
            new Request(ENCRYPT, encrypt, bearer, 393216),
            new Request(DECRYPT, decrypt, bearer, 393216));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void enforcesBothWireBoundariesAndRecoversOnAllRoutes(boolean chunked) throws Exception {
        var requests = requests();
        long before = operations.count();
        for (var r : requests) {
            oversized(post(r.path(), padded(r.body(), r.limit() + 1), r.auth(), chunked));
            assertNoWork();
            assertEquals(before, operations.count());
        }
        for (var r : requests) {
            var response = post(r.path(), padded(r.body(), r.limit()), r.auth(), chunked);
            switch (r.path()) {
                case REGISTER -> {
                    assertEquals(201, response.statusCode());
                    assertTrue(users.existsByUsername(candidate));
                }
                case LOGIN -> field(response, "accessToken");
                case ENCRYPT -> assertEquals(data.length + 28,
                    Base64.getDecoder().decode(field(response, "payloadBase64")).length);
                case DECRYPT -> assertRecovered(response, data);
                default -> fail();
            }
        }
        assertEquals(1, calls(encoder, "encode"));
        assertEquals(1, calls(tokens, "generateAccessToken"));
        assertEquals(1, calls(cipher, "encrypt"));
        assertEquals(1, calls(cipher, "decrypt"));
        assertEquals(before + 2, operations.count());
        assertJobCalls(0, 0, 0);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void overflowPrecedesJsonParsingOnEveryRoute(boolean chunked) throws Exception {
        byte[] invalid = "!".getBytes(UTF_8);
        var requests = requests();
        long before = operations.count();
        for (var r : requests) {
            oversized(post(r.path(), padded(invalid, r.limit() + 1), r.auth(), chunked));
            error(post(r.path(), padded(invalid, 16), r.auth(), chunked), 400,
                "MALFORMED_REQUEST", "Invalid or unreadable request body.");
        }
        assertNoWork();
        assertEquals(before, operations.count());
        assertEquals(200, post(ENCRYPT, encryption(data), login(owner), chunked).statusCode());
    }

    @Test
    void securityAndMediaChecksPrecedeSizeWithExplicitRecovery() throws Exception {
        var requests = requests();
        long before = operations.count();
        for (var r : requests) {
            byte[] excess = padded(r.body(), r.limit() + 1);
            if (r.auth() != null) {
                var denied = post(r.path(), excess, null, false);
                assertEquals(401, denied.statusCode());
                assertEquals("Bearer", denied.headers().firstValue("WWW-Authenticate").orElseThrow());
                assertTrue("UNAUTHORIZED".equals(mapper.readTree(denied.body()).path("code").asString("")));
            }
            for (var response : List.of(
                    send(r.path(), excess, r.auth(), false, "text/plain", null),
                    send(r.path(), r.body(), r.auth(), false, JSON, "gzip"))) {
                error(response, 415, "UNSUPPORTED_REQUEST_MEDIA_TYPE",
                    "Unsupported request media type or encoding.");
            }
        }
        assertNoWork();
        assertEquals(before, operations.count());
        byte[] utf16 = mapper.writeValueAsString(new LoginRequest(owner, input))
            .getBytes(java.nio.charset.StandardCharsets.UTF_16);
        String recovered = field(send(LOGIN, utf16, null, false, "application/json;charset=UTF-16",
            "identity"), "accessToken");
        assertEquals(200, send(ENCRYPT, encryption(data), "Bearer " + recovered, true,
            JSON, "identity").statusCode());
    }

    @Test
    void incompleteFixedBodiesAbortBeforeApplicationWorkAndRecover() throws Exception {
        var requests = requests();
        long before = operations.count();
        for (var request : requests) {
            truncate(request);
            assertNoWork();
            assertEquals(before, operations.count());
        }
        assertEquals(201, post(REGISTER, requests.getFirst().body(), null, false).statusCode());
        String recovered = login(candidate);
        var encrypted = post(ENCRYPT, encryption(data), recovered, false);
        assertRecovered(post(DECRYPT, decryption(encrypted), recovered, false), data);
        assertEquals(before + 2, operations.count());
    }

    private void truncate(Request request) throws Exception {
        // A complete, valid JSON document, but one byte short of the declared HTTP entity.
        String id = UUID.randomUUID().toString();
        int declared = request.body().length + 1;
        assertTrue(declared < request.limit());
        var frame = new Frame();
        observation.frames.put(id, frame);
        try (var socket = new Socket()) {
            socket.connect(new InetSocketAddress("127.0.0.1", port), 5000);
            socket.setSoTimeout(10000);
            String auth = request.auth() == null ? "" : "Authorization: " + request.auth() + "\r\n";
            String headers = "POST " + request.path() + " HTTP/1.1\r\nHost: 127.0.0.1:" + port
                + "\r\nConnection: close\r\n" + TRACE + ": " + id + "\r\n" + auth
                + "Content-Type: application/json\r\nContent-Length: " + declared + "\r\n\r\n";
            var out = socket.getOutputStream();
            out.write(headers.getBytes(US_ASCII));
            out.write(request.body());
            out.flush();
            socket.shutdownOutput();
            frame.check(false, declared);
            assertNotNull(frame.ioFailure);
            assertNotEquals(413, frame.status);

            String outcome;
            try {
                byte[] prefix = socket.getInputStream().readNBytes(12);
                if (prefix.length == 12) {
                    String status = new String(prefix, US_ASCII);
                    assertTrue(status.matches("HTTP/1\\.[01] [45][0-9]{2}"));
                    outcome = status.substring(9);
                    assertNotEquals("413", outcome);
                } else {
                    outcome = "EOF without complete status";
                }
            } catch (SocketException closed) {
                outcome = "socket closed";
            }
            System.out.printf("Truncated %s: sent=%d declared=%d serverIO=%s transport=%s%n",
                request.path(), request.body().length, declared, frame.ioFailure, outcome);
        } finally {
            observation.frames.remove(id);
        }
    }

    @Test
    void concurrentRequestsKeepBodiesAndOwnersSeparate() throws Exception {
        assertEquals(201, post(REGISTER, json(new RegisterRequest(candidate, input)), null, false).statusCode());
        long peerId = users.findByUsername(candidate).orElseThrow().getId();
        String peer = login(candidate);
        byte[] other = UUID.randomUUID().toString().getBytes(UTF_8);
        var requests = List.of(
            new Request(LOGIN, json(new LoginRequest(owner, input)), null, 4096),
            new Request(LOGIN, json(new LoginRequest(candidate, input)), null, 4097),
            new Request(ENCRYPT, encryption(data), bearer, 393216),
            new Request(ENCRYPT, encryption(other), peer, 393216),
            new Request(ENCRYPT, encryption(new byte[1]), peer, 393217));
        clearInvocations(tokens, encoder, cipher);
        var ready = new CountDownLatch(requests.size());
        var start = new CountDownLatch(1);
        var workers = Executors.newFixedThreadPool(requests.size());
        var responses = new ArrayList<Future<HttpResponse<byte[]>>>();
        try {
            for (var r : requests) {
                responses.add(workers.submit(() -> {
                    byte[] body = padded(r.body(), r.limit());
                    ready.countDown();
                    assertTrue(start.await(10, SECONDS));
                    return post(r.path(), body, r.auth(), true);
                }));
            }
            assertTrue(ready.await(10, SECONDS));
            start.countDown();
            String renewed = "Bearer " + field(responses.get(0).get(20, SECONDS), "accessToken");
            oversized(responses.get(1).get(20, SECONDS));
            var first = decryption(responses.get(2).get(20, SECONDS));
            var second = decryption(responses.get(3).get(20, SECONDS));
            oversized(responses.get(4).get(20, SECONDS));
            assertEquals(1, calls(encoder, "matches"));
            assertEquals(1, calls(tokens, "generateAccessToken"));
            assertEquals(2, calls(cipher, "encrypt"));
            assertEquals(1, operations.countByUserId(ownerId));
            assertEquals(1, operations.countByUserId(peerId));
            assertRecovered(post(DECRYPT, first, renewed, false), data);
            assertRecovered(post(DECRYPT, second, login(candidate), false), other);
            assertEquals(2, operations.countByUserId(ownerId));
            assertEquals(2, operations.countByUserId(peerId));
            assertJobCalls(0, 0, 0);
        } finally {
            start.countDown();
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(20, SECONDS));
        }
    }

    @Test
    void onlyJobTrafficChargesBudgetsAndReservesExecution() throws Exception {
        for (var r : requests()) {
            oversized(post(r.path(), padded(r.body(), r.limit() + 1), r.auth(), true));
            assertEquals(r.path().equals(REGISTER) ? 201 : 200,
                post(r.path(), r.body(), r.auth(), false).statusCode());
        }
        assertJobCalls(0, 0, 0);
        var query = new JobListQuery(0, 32, null);
        assertEquals(0, jobs.listOwned(ownerId, query).totalElements());
        assertEquals(0, jobs.listOwned(users.findByUsername(candidate).orElseThrow().getId(), query)
            .totalElements());

        byte[] matrix = BODY.getBytes(UTF_8);
        int attempts = 0;
        int accepted = 0;
        for (boolean chunked : new boolean[]{false, true}) {
            var rejected = post(MATRIX, padded(matrix, 4097), bearer, chunked);
            error(rejected, 413, "JOB_REQUEST_TOO_LARGE", "The job request exceeds 4096 bytes.");
            assertJobCalls(++attempts, 0, accepted);
            assertEquals(accepted, jobs.listOwned(ownerId, query).totalElements());

            var response = post(MATRIX, padded(matrix, 4096), bearer, chunked);
            assertEquals(202, response.statusCode());
            assertJobCalls(++attempts, 0, ++accepted);
            UUID id = UUID.fromString(mapper.readTree(response.body()).get("jobId").asString());
            long deadline = System.nanoTime() + SECONDS.toNanos(10);
            while (jobs.findOwned(ownerId, id).orElseThrow().completedAt() == null) {
                assertTrue(deadline - System.nanoTime() > 0, "Job did not complete");
                Thread.yield();
            }
            assertEquals(JobStatus.SUCCEEDED, jobs.findOwned(ownerId, id).orElseThrow().status());
        }
        var listing = HttpRequest.newBuilder(URI.create(base() + "/api/v1/jobs"))
            .timeout(Duration.ofSeconds(10)).header("Authorization", bearer).GET().build();
        var response = client.send(listing, ofByteArray());
        assertEquals(200, response.statusCode());
        var page = mapper.readTree(response.body());
        assertEquals(2, page.get("totalElements").asInt());
        assertEquals(0, page.get("activeCount").asInt());
        assertJobCalls(4, 1, 2);
    }

    private void assertJobCalls(int submissions, int polls, int accepted) {
        for (String method : List.of("global", "user")) {
            var routes = mockingDetails(budgets).getInvocations().stream()
                .filter(call -> call.getMethod().getName().equals(method))
                .map(call -> call.getArguments()[0].toString()).toList();
            assertEquals(submissions, routes.stream().filter("SUBMIT"::equals).count());
            assertEquals(polls, routes.stream().filter("POLL"::equals).count());
        }
        assertEquals(accepted, calls(jobs, "submit"));
        assertEquals(accepted, calls(executor, "submit"));
    }
}
