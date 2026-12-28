package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static java.net.http.HttpResponse.BodyHandlers.ofByteArray;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never",
    "server.address=127.0.0.1",
    "cryptoflow.resources.authentication.max-concurrent-password-operations=2"
})
@Import(MariaDbTestConfiguration.class)
@DirtiesContext
class AuthenticationResourceIntegrationTest {

    @LocalServerPort private int port;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private JsonMapper mapper;
    @MockitoSpyBean private PasswordEncoder encoder;
    @MockitoSpyBean private JwtTokenService tokens;

    private final String owner = "auth" + UUID.randomUUID().toString().replace("-", "");
    private final String input = UUID.randomUUID().toString();
    private HttpClient client;

    @BeforeEach
    void prepareAccount() throws Exception {
        assertDatabase();
        client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();
        assertEquals(201, send(register(owner)).statusCode());
        assertTrue(users.findByUsername(owner).orElseThrow().getPasswordHash().startsWith("$2a$12$"));
        clearInvocations(encoder, tokens);
    }

    private void assertDatabase() {
        assertEquals("cryptoflow_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
    }

    @AfterEach
    void cleanup() throws Exception {
        if (client != null) {
            client.shutdown();
            try {
                assertTrue(client.awaitTermination(Duration.ofSeconds(10)));
            } finally {
                client.shutdownNow();
            }
        }
        assertDatabase();
        jdbc.update("DELETE FROM users WHERE username IN (?, ?, ?)", owner, owner + "new", owner + "extra");
    }

    @Test
    void mixedRequestsShareCapacityAndRecoverWithoutRejectedSideEffects() throws Exception {
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var active = new AtomicInteger();
        var peak = new AtomicInteger();
        Answer<Object> hold = invocation -> {
            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                entered.countDown();
                assertTrue(release.await(30, SECONDS));
                return invocation.callRealMethod();
            } finally {
                active.decrementAndGet();
            }
        };
        doAnswer(hold).when(encoder).encode(any());
        doAnswer(hold).when(encoder).matches(any(), anyString());

        var registering = client.sendAsync(register(owner + "new"), ofByteArray());
        try {
            var loggingIn = client.sendAsync(login(owner, input), ofByteArray());
            try {
                assertTrue(entered.await(10, SECONDS));
                assertEquals(2, active.get());
                assertOverload(send(register(owner + "extra")));
                assertOverload(send(login(owner, input)));
                assertOverload(send(login(owner + "missing", input)));
                assertError(send(register(owner)), 409, "USERNAME_ALREADY_EXISTS", "Username already exists.");
                assertError(send(register("!")), 400, "VALIDATION_FAILED", "Invalid authentication input.");
                assertError(send(login(owner, "")), 400, "VALIDATION_FAILED", "Invalid authentication input.");
                assertInvalidCredentials(send(login("!", input)));
                assertEquals(2, active.get());
                assertEquals(1, calls(encoder, "encode"));
                assertEquals(1, calls(encoder, "matches"));
                assertEquals(0, calls(tokens, "generateAccessToken"));
                assertFalse(users.existsByUsername(owner + "extra"));
            } finally {
                release.countDown();
            }
            assertLogin(loggingIn.get(15, SECONDS));
            assertEquals(201, registering.get(15, SECONDS).statusCode());
        } finally {
            release.countDown();
        }
        assertEquals(0, active.get());
        assertEquals(2, peak.get());
        assertTrue(users.existsByUsername(owner + "new"));
        assertFalse(users.existsByUsername(owner + "extra"));
        assertInvalidCredentials(send(login(owner, UUID.randomUUID().toString())));
        assertInvalidCredentials(send(login(owner + "missing", input)));
        assertEquals(3, calls(encoder, "matches"));
        assertEquals(1, calls(tokens, "generateAccessToken"));
        assertLogin(send(login(owner, input)));
    }

    @Test
    void delegateFailureReturnsServerErrorAndFreesTheOnlyRemainingSlot() throws Exception {
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        doAnswer(invocation -> {
            entered.countDown();
            assertTrue(release.await(30, SECONDS));
            return invocation.callRealMethod();
        }).when(encoder).encode(any());
        doThrow(new IllegalStateException("Controlled delegate failure"))
            .doCallRealMethod().when(encoder).matches(any(), anyString());

        var registration = client.sendAsync(register(owner + "new"), ofByteArray());
        try {
            assertTrue(entered.await(10, SECONDS));
            // An arbitrary encoder failure is outside AuthExceptionHandler's specific mappings.
            var response = send(login(owner, input));
            assertEquals(500, response.statusCode());
            var error = mapper.readTree(response.body());
            assertEquals(500, error.path("status").asInt());
            assertFalse(error.has("trace") || error.has("exception") || error.has("accessToken"));
            assertFalse(error.toString().contains("Controlled delegate failure"));
            assertEquals(0, calls(tokens, "generateAccessToken"));
            assertLogin(send(login(owner, input)));
            assertEquals(2, calls(encoder, "matches"));
            assertFalse(registration.isDone());
        } finally {
            release.countDown();
        }
        assertEquals(201, registration.get(15, SECONDS).statusCode());
    }

    // Count only method names so assertion diagnostics never render the invocation arguments.
    private static long calls(Object spy, String method) {
        return mockingDetails(spy).getInvocations().stream()
            .filter(call -> call.getMethod().getName().equals(method)).count();
    }

    private HttpRequest register(String name) {
        return request("register", new RegisterRequest(name, input));
    }

    private HttpRequest login(String name, String value) {
        return request("login", new LoginRequest(name, value));
    }

    private HttpRequest request(String action, Object body) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/auth/" + action))
            .timeout(Duration.ofSeconds(40))
            .header("Content-Type", "application/json").header("Accept", "application/json")
            .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body))).build();
    }

    private HttpResponse<byte[]> send(HttpRequest request) throws Exception {
        return client.send(request, ofByteArray());
    }

    private void assertLogin(HttpResponse<byte[]> response) {
        assertEquals(200, response.statusCode());
        assertFalse(mapper.readTree(response.body()).path("accessToken").asString("").isBlank());
    }

    private void assertOverload(HttpResponse<byte[]> response) {
        assertError(response, 503, "AUTH_SERVICE_UNAVAILABLE",
            "The authentication service is temporarily unavailable. Please try again later.");
        assertTrue(response.headers().allValues("Retry-After").isEmpty());
        assertTrue(response.headers().allValues("WWW-Authenticate").isEmpty());
    }

    private void assertInvalidCredentials(HttpResponse<byte[]> response) {
        assertError(response, 401, "INVALID_CREDENTIALS", "Invalid username or password.");
    }

    private void assertError(HttpResponse<byte[]> response, int status, String code, String message) {
        assertEquals(status, response.statusCode());
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
        var body = mapper.readTree(response.body());
        assertEquals(2, body.size());
        assertTrue(code.equals(body.path("code").asString("")));
        assertTrue(message.equals(body.path("message").asString("")));
        assertFalse(body.has("accessToken"));
    }
}
