package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.AuthenticationResourceProperties;
import io.github.bagpiper1458.cryptoflow.config.JobProperties;
import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.config.PasswordConfiguration;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.job.MatrixJobRequest;
import io.github.bagpiper1458.cryptoflow.exception.AuthenticationCapacityExceededException;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JobRateLimiter;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;
import io.github.bagpiper1458.cryptoflow.service.PasswordWorkLimiter;

import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.support.TestPropertySourceUtils;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import static io.github.bagpiper1458.cryptoflow.entity.OperationType.DECRYPT;
import static io.github.bagpiper1458.cryptoflow.entity.OperationType.ENCRYPT;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture.STANDARD_1;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType.TOEPLITZ;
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
class ResourceIsolationConcurrencyTest {

    @LocalServerPort private int port;
    @Autowired private AuthenticationResourceProperties capacity;
    @Autowired private JobProperties jobs;
    @Autowired private BoundedJobExecutor executor;
    @Autowired private JsonMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private CryptoOperationRepository operations;
    @MockitoSpyBean private PasswordEncoder encoder;
    @MockitoSpyBean private JwtTokenService tokens;
    @MockitoSpyBean private JobRateLimiter budgets;

    private final String owner = "isolation" + UUID.randomUUID().toString().replace("-", "");
    private final String input = UUID.randomUUID().toString();
    private final AtomicInteger active = new AtomicInteger();
    private final AtomicInteger entries = new AtomicInteger();
    private HttpClient client;

    private static class Gate {
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);

        void hold() {
            entered.countDown();
            await(release, 60);
        }
    }

    private static void await(CountDownLatch signal, int seconds) {
        try {
            assertTrue(signal.await(seconds, SECONDS), "Timed out waiting for test coordination");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError(interrupted);
        }
    }

    @Test
    void saturatedPasswordsLeaveProtectedWorkloadsAvailableAcrossSlotReuse() throws Exception {
        assertDatabase();
        assertEquals(2, capacity.maxConcurrentPasswordOperations());
        client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5)).build();
        try {
            long id = register(owner);
            long otherId = register(owner + "peer");
            String bearer = login(owner);
            String peer = login(owner + "peer");
            assertTrue(users.findByUsername(owner).orElseThrow().getPasswordHash().startsWith("$2a$12$"));
            clearInvocations(tokens);
            exerciseCapacity(id, otherId, bearer, peer);
        } finally {
            client.shutdown();
            try {
                assertTrue(client.awaitTermination(Duration.ofSeconds(15)));
            } finally {
                client.shutdownNow();
                assertDatabase();
                for (String name : List.of(owner, owner + "peer", owner + "held", owner + "rejected")) {
                    users.findByUsername(name).ifPresent(user -> {
                        jdbc.update("DELETE FROM crypto_operations WHERE user_id = ?", user.getId());
                        users.deleteById(user.getId());
                    });
                }
            }
        }
    }

    private void assertDatabase() {
        assertEquals("cryptoflow_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
    }

    private void exerciseCapacity(long id, long otherId, String bearer, String peer) throws Exception {
        // Hold one registration across three successive occupants of the other slot.
        var gates = List.of(new Gate(), new Gate(), new Gate(), new Gate());
        Answer<Object> controlled = invocation -> {
            int index = entries.getAndIncrement();
            active.incrementAndGet();
            try {
                if (index < gates.size()) {
                    gates.get(index).hold();
                }
                return invocation.callRealMethod();
            } finally {
                active.decrementAndGet();
            }
        };
        doAnswer(controlled).when(encoder).encode(any());
        doAnswer(controlled).when(encoder).matches(any(), anyString());

        var held = client.sendAsync(request("auth/register", null,
            new RegisterRequest(owner + "held", input)), ofByteArray());
        try {
            await(gates.getFirst().entered, 10);
            for (int round = 1; round < gates.size(); round++) {
                var gate = gates.get(round);
                var admitted = client.sendAsync(request("auth/login", null, new LoginRequest(owner, input)),
                    ofByteArray());
                await(gate.entered, 10);
                assertSaturated(round);
                if (round == 1) {
                    verifySynchronousWork(id, otherId, bearer, peer);
                    assertBudgets(0, 0);
                    verifyJobs(bearer, peer);
                    assertEquals(2, operations.countByUserId(id));
                    assertEquals(0, operations.countByUserId(otherId));
                    assertSaturated(round);
                }
                assertBudgets(3, 6);
                gate.release.countDown();
                assertLogin(admitted.get(15, SECONDS));
                assertEquals(1, active.get());
                assertFalse(held.isDone());
                assertEquals(round, issuedTokens());
            }
        } finally {
            gates.forEach(gate -> gate.release.countDown());
        }
        assertEquals(201, held.get(15, SECONDS).statusCode());
        assertTrue(users.existsByUsername(owner + "held"));
        assertFalse(users.existsByUsername(owner + "rejected"));
        assertEquals(0, active.get());
        assertEquals(4, entries.get());
        login(owner);
        assertEquals(5, entries.get());
        assertEquals(0, active.get());
        assertBudgets(3, 6);
    }

    private void assertSaturated(int round) throws Exception {
        assertEquals(2, active.get());
        for (var rejected : List.of(
                request("auth/register", null, new RegisterRequest(owner + "rejected", input)),
                request("auth/login", null, new LoginRequest(owner, input)))) {
            var response = client.send(rejected, ofByteArray());
            assertEquals(503, response.statusCode());
            var error = mapper.readTree(response.body());
            assertTrue("AUTH_SERVICE_UNAVAILABLE".equals(error.path("code").asString("")));
            assertFalse(error.has("accessToken"));
        }
        assertEquals(round - 1, issuedTokens());
        assertFalse(users.existsByUsername(owner + "rejected"));
        assertEquals(round + 1, entries.get());
        assertEquals(2, active.get());
    }

    private long issuedTokens() {
        return mockingDetails(tokens).getInvocations().stream()
            .filter(i -> i.getMethod().getName().equals("generateAccessToken")).count();
    }

    private void assertBudgets(int submissions, int polls) {
        // Observe both real admission methods without stubbing their decisions or changing their clocks.
        for (String method : List.of("global", "user")) {
            var routes = mockingDetails(budgets).getInvocations().stream()
                .filter(i -> i.getMethod().getName().equals(method))
                .map(i -> i.getArguments()[0].toString()).toList();
            assertEquals(submissions, routes.stream().filter("SUBMIT"::equals).count());
            assertEquals(polls, routes.stream().filter("POLL"::equals).count());
        }
    }

    private void verifySynchronousWork(long id, long otherId, String bearer, String peer) throws Exception {
        var status = api("status", null, null, 200);
        assertEquals("CryptoFlow", status.get("application").asString());
        assertEquals("UP", status.get("status").asString());
        assertEquals(id, api("users/me", bearer, null, 200).get("id").asLong());
        assertEquals(otherId, api("users/me", peer, null, 200).get("id").asLong());
        assertNotEquals(id, otherId);
        String key = randomData(16);
        String data = randomData(32);
        String aad = randomData(8);
        var encrypted = api("crypto/encrypt", bearer, new EncryptRequest(key, data, aad), 200);
        var decrypted = api("crypto/decrypt", bearer,
            new DecryptRequest(key, encrypted.get("payloadBase64").asString(), aad), 200);
        assertTrue(data.equals(decrypted.get("plaintextBase64").asString()), "Round trip failed");
        assertEquals(1, operations.countByUserIdAndOperationType(id, ENCRYPT));
        assertEquals(1, operations.countByUserIdAndOperationType(id, DECRYPT));
        var stats = api("crypto/statistics", bearer, null, 200);
        assertEquals(2, stats.get("totalOperations").asInt());
        assertEquals(1, stats.get("encryptionCount").asInt());
        assertEquals(1, stats.get("decryptionCount").asInt());
        var history = api("crypto/operations", bearer, null, 200);
        assertEquals(2, history.get("totalElements").asInt());
        assertEquals(2, history.get("operations").size());
        assertEquals(0, api("crypto/statistics", peer, null, 200).get("totalOperations").asInt());
        assertEquals(0, api("crypto/operations", peer, null, 200).get("operations").size());
    }

    private static String randomData(int size) {
        byte[] bytes = new byte[size];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private void verifyJobs(String bearer, String peer) throws Exception {
        assertEquals(2, jobs.workerCount());
        assertEquals(16, jobs.queueCapacity());
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var handles = new ArrayList<BoundedJobExecutor.TaskHandle>();
        var ids = new ArrayList<UUID>();
        try (AutoCloseable cleanup = () -> {
            release.countDown();
            long deadline = System.nanoTime() + SECONDS.toNanos(15);
            for (var task : handles) {
                task.await(Duration.ofNanos(Math.max(0, deadline - System.nanoTime())));
            }
        }) {
            for (int i = 0; i < 2; i++) {
                handles.add(executor.submit(() -> {
                    started.countDown();
                    await(release, 20);
                }));
            }
            await(started, 10);
            for (int vectors = 1; vectors <= 2; vectors++) {
                var accepted = api("jobs/matrix", bearer,
                    new MatrixJobRequest(TOEPLITZ, 64, vectors, STANDARD_1), 202);
                assertEquals("MATRIX_VERIFICATION", accepted.get("jobType").asString());
                assertFalse(accepted.has("status"));
                ids.add(UUID.fromString(accepted.get("jobId").asString()));
            }
            assertNotEquals(ids.getFirst(), ids.getLast());
            var queued = api("jobs", bearer, null, 200);
            assertEquals(2, queued.get("activeCount").asInt());
            assertEquals(2, queued.get("totalElements").asInt());
            for (var job : queued.get("jobs")) {
                assertEquals("QUEUED", job.get("status").asString());
            }
            var excess = api("jobs/matrix", bearer, new MatrixJobRequest(TOEPLITZ, 64, 3, STANDARD_1), 429);
            assertEquals("JOB_ACTIVE_LIMIT_EXCEEDED", excess.get("code").asString());

            // Two FIFO fences rendezvous only after both preceding matrix tasks have exited.
            var fences = new CountDownLatch(2);
            for (int i = 0; i < 2; i++) {
                handles.add(executor.submit(() -> {
                    fences.countDown();
                    await(fences, 10);
                }));
            }
            for (int i = 0; i < jobs.queueCapacity() - ids.size() - 2; i++) {
                handles.add(executor.submit(() -> {}));
            }
            assertThrows(RejectedExecutionException.class, () -> executor.submit(() -> {}));
        }
        for (int i = 0; i < ids.size(); i++) {
            var snapshot = api("jobs/" + ids.get(i), bearer, null, 200);
            assertEquals(ids.get(i).toString(), snapshot.get("jobId").asString());
            assertEquals("SUCCEEDED", snapshot.get("status").asString());
            var result = snapshot.get("result");
            assertTrue(result.get("allMatched").asBoolean());
            assertEquals("TOEPLITZ", result.get("matrixType").asString());
            assertEquals(64, result.get("dimension").asInt());
            assertEquals(i + 1, result.get("vectorsVerified").asInt());
        }
        var foreign = api("jobs/" + ids.getFirst(), peer, null, 404);
        assertEquals("JOB_NOT_FOUND", foreign.get("code").asString());
        assertEquals(0, api("jobs", peer, null, 200).get("totalElements").asInt());
        var completed = api("jobs", bearer, null, 200);
        assertEquals(0, completed.get("activeCount").asInt());
        assertEquals(2, completed.get("totalElements").asInt());
    }

    private long register(String name) throws Exception {
        return api("auth/register", null, new RegisterRequest(name, input), 201).get("id").asLong();
    }

    private String login(String name) throws Exception {
        return assertLogin(client.send(request("auth/login", null, new LoginRequest(name, input)), ofByteArray()));
    }

    private String assertLogin(HttpResponse<byte[]> response) {
        assertEquals(200, response.statusCode());
        var body = mapper.readTree(response.body());
        assertTrue("Bearer".equals(body.path("tokenType").asString("")));
        String token = body.path("accessToken").asString("");
        assertFalse(token.isBlank());
        return "Bearer " + token;
    }

    private HttpRequest request(String path, String bearer, Object body) {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/" + path))
            .timeout(Duration.ofSeconds(75));
        if (bearer != null) {
            builder.header("Authorization", bearer);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body)));
        }
        return builder.build();
    }

    private JsonNode api(String path, String bearer, Object body, int expected) throws Exception {
        var response = client.send(request(path, bearer, body), ofByteArray());
        assertEquals(expected, response.statusCode());
        var json = mapper.readTree(response.body());
        if (expected == 202) {
            assertEquals("/api/v1/jobs/" + json.get("jobId").asString(),
                response.headers().firstValue("Location").orElseThrow());
        }
        return json;
    }

    @Test
    void contextCloseDoesNotReturnAPermitOwnedByAnActiveDelegate() throws Exception {
        var work = new Gate();
        var closing = new Gate();
        var workers = Executors.newFixedThreadPool(2);
        try (var context = new AnnotationConfigApplicationContext()) {
            TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context,
                "cryptoflow.resources.authentication.max-concurrent-password-operations=1");
            context.getBeanFactory().addBeanPostProcessor(new BeanPostProcessor() {
                @Override
                public Object postProcessAfterInitialization(Object bean, String name) {
                    return bean instanceof PasswordEncoder ? spy(bean) : bean;
                }
            });
            context.register(PasswordConfiguration.class);
            context.refresh();
            var limiter = context.getBean(PasswordWorkLimiter.class);
            var delegate = context.getBean(PasswordEncoder.class);
            var calls = new AtomicInteger();
            doAnswer(invocation -> {
                calls.incrementAndGet();
                work.hold();
                return invocation.callRealMethod();
            }).when(delegate).encode(any());
            try {
                var operation = workers.submit(() -> limiter.encode(input));
                await(work.entered, 10);
                context.addApplicationListener(event -> {
                    if (event instanceof ContextClosedEvent && event.getSource() == context) {
                        closing.hold();
                    }
                });
                var close = workers.submit(context::close);
                await(closing.entered, 10);
                // Probe only the captured limiter's accounting, never new HTTP admission after shutdown.
                assertFalse(close.isDone());
                assertThrows(AuthenticationCapacityExceededException.class, () -> limiter.encode(input));
                closing.release.countDown();
                close.get(10, SECONDS);
                assertFalse(context.isActive());
                assertFalse(operation.isDone());
                assertThrows(AuthenticationCapacityExceededException.class, () -> limiter.encode(input));
                assertEquals(1, calls.get());
                work.release.countDown();
                String encoded = operation.get(10, SECONDS);
                assertTrue(encoded.startsWith("$2a$12$"));
                assertTrue(limiter.matches(input, encoded));
            } finally {
                closing.release.countDown();
                work.release.countDown();
            }
        } finally {
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(15, SECONDS));
        }
    }
}
