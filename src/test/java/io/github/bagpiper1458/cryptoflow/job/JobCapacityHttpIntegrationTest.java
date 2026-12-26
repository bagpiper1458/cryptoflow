package io.github.bagpiper1458.cryptoflow.job;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.annotation.DirtiesContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.config.JobProperties;
import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.TestUsers;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.job.MatrixJobRequest;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.security.JobRateLimiterTest.FixedWindowClock;

import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.MATRIX;
import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.ROOT;
import static io.github.bagpiper1458.cryptoflow.entity.OperationType.*;
import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.*;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture.STANDARD_1;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType.CIRCULANT;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never",
    "server.address=127.0.0.1"
})
@Import({MariaDbTestConfiguration.class, TestUsers.class, FixedWindowClock.class,
    JobCapacityHttpIntegrationTest.Controls.class})
@DirtiesContext
class JobCapacityHttpIntegrationTest {

    private static final Duration BATCH = Duration.ofSeconds(60);
    private record Accepted(int user, int marker, UUID id) {}

    @TestConfiguration(proxyBeanMethods = false)
    static class Controls {
        final CountDownLatch running = new CountDownLatch(2);
        final CountDownLatch releaseFirst = new CountDownLatch(1);
        final CountDownLatch nextStarted = new CountDownLatch(1);
        final CountDownLatch releaseOthers = new CountDownLatch(1);
        final AtomicInteger active = new AtomicInteger();
        final AtomicInteger peak = new AtomicInteger();
        final Map<Integer, Thread> entries = new ConcurrentHashMap<>();
        final ConcurrentLinkedQueue<Integer> calculations = new ConcurrentLinkedQueue<>();
        final ConcurrentLinkedQueue<BoundedJobExecutor.TaskHandle> handles = new ConcurrentLinkedQueue<>();
        final Set<Thread> workers = ConcurrentHashMap.newKeySet();
        final MatrixJobProcessor processor = new MatrixJobProcessor(() -> 0L);

        @Bean
        @Primary
        JobService observedJobs(BoundedJobExecutor pool) {
            // Hold business time fixed while measuring capacity. The real safety waits remain bounded.
            var registry = new JobRegistry(Clock.systemUTC(), () -> 0L);
            return new JobService(pool, registry, this::verify, task -> {
                var handle = pool.submit(() -> {
                    workers.add(Thread.currentThread());
                    assertIsolated();
                    try {
                        task.run();
                    } finally {
                        assertIsolated();
                    }
                });
                handles.add(handle);
                return handle;
            });
        }

        MatrixJobResult verify(MatrixJobCommand command, long start)
                throws InterruptedException, java.util.concurrent.TimeoutException {
            int marker = command.vectorCount();
            peak.accumulateAndGet(active.incrementAndGet(), Math::max);
            try {
                assertNull(entries.putIfAbsent(marker, Thread.currentThread()));
                if (marker <= 2) {
                    running.countDown();
                } else {
                    nextStarted.countDown();
                }
                var gate = marker == 1 ? releaseFirst : releaseOthers;
                assertTrue(gate.await(BATCH.toSeconds(), TimeUnit.SECONDS), "Verification gate timed out");
                calculations.add(marker);
                return processor.verify(command, start);
            } finally {
                active.decrementAndGet();
            }
        }

        void release() {
            releaseFirst.countDown();
            releaseOthers.countDown();
        }

        void awaitHandles() {
            long end = System.nanoTime() + BATCH.toNanos();
            assertAll(handles.stream().map(handle -> (Executable) () ->
                handle.await(Duration.ofNanos(Math.max(0, end - System.nanoTime())))));
        }
    }

    @LocalServerPort private int port;
    @Autowired private Controls controls;
    @Autowired private JobProperties properties;
    @Autowired private JobService jobs;
    @Autowired private BoundedJobExecutor pool;
    @Autowired private TestUsers users;
    @Autowired private JsonMapper mapper;
    @Autowired private CryptoOperationRepository operations;

    private final List<Long> owners = new ArrayList<>();
    private final List<String> tokens = new ArrayList<>();
    private final HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
        .connectTimeout(Duration.ofSeconds(5)).build();

    @AfterEach
    void cleanup() {
        controls.release();
        client.shutdownNow();
        jobs.shutdown();
        assertAll(
            () -> assertTrue(client.awaitTermination(Duration.ofSeconds(10))),
            () -> assertTrue(pool.isTerminated()),
            () -> assertAll(controls.workers.stream().map(thread -> (Executable) () ->
                assertTrue(thread.join(Duration.ofSeconds(5))))),
            controls::awaitHandles,
            () -> {
                assertTrue(client.isTerminated() && pool.isTerminated());
                users.cleanup();
            }
        );
    }

    @Test
    void shouldEnforceDefaultCapacityAndRecoverAcrossAuthenticatedUsers() throws Exception {
        assertEquals(2, properties.workerCount());
        assertEquals(16, properties.queueCapacity());
        for (int i = 0; i < 10; i++) {
            long owner = users.create();
            owners.add(owner);
            tokens.add(users.bearer(owner));
            assertEquals(0, operations.countByUserId(owner));
        }
        var accepted = new ArrayList<Accepted>();
        try {
            accepted.addAll(race(2, BATCH, i -> submit(i, i + 1)));
            await(controls.running);
            // Keep users 0 and 1 out of the first waiting batch so reuse crosses owner boundaries.
            accepted.addAll(race(8, BATCH, i -> submit(2 + i % 7, 3 + i)));
            accepted.addAll(race(8, BATCH, i -> submit(i < 6 ? 3 + i : i - 6, 11 + i)));
            assertEquals(18, accepted.stream().map(Accepted::id).distinct().count());
            assertEquals(2, controls.active.get());
            assertEquals(Set.of(1, 2), controls.entries.keySet());
            assertEquals(18, controls.handles.size());
            for (var job : accepted) {
                poll(job, job.marker() <= 2 ? "RUNNING" : "QUEUED");
            }
            crossOwnerPoll(accepted);
            reject(9, 19, 503, "JOB_SERVICE_UNAVAILABLE");
            reject(0, 20, 429, "JOB_ACTIVE_LIMIT_EXCEEDED");
            assertEquals(18, controls.handles.size());
            verifySynchronousApis();
            assertEquals(2, controls.active.get());
            assertTrue(controls.calculations.isEmpty());

            controls.releaseFirst.countDown();
            await(controls.nextStarted);
            assertEquals(3, controls.entries.size());
            assertSame(controls.entries.get(1), controls.entries.entrySet().stream()
                .filter(e -> e.getKey() > 2).findFirst().orElseThrow().getValue());
            accepted.add(submit(9, 21));
        } finally {
            controls.release();
        }

        controls.awaitHandles();
        assertEquals(19, controls.handles.size());
        assertEquals(19, accepted.stream().map(Accepted::id).distinct().count());
        assertEquals(2, controls.peak.get());
        assertEquals(0, controls.active.get());
        assertEquals(2, controls.workers.size());
        var expected = IntStream.concat(IntStream.rangeClosed(1, 18), IntStream.of(21)).boxed().toList();
        assertEquals(expected, controls.entries.keySet().stream().sorted().toList());
        assertEquals(expected, controls.calculations.stream().sorted().toList());
        for (var job : accepted) {
            poll(job, "SUCCEEDED");
        }
        crossOwnerPoll(accepted);
        for (int i = 0; i < owners.size(); i++) {
            assertEquals(i == 0 ? 2 : 0, operations.countByUserId(owners.get(i)));
        }
    }

    private HttpResponse<byte[]> send(int user, String path, Object body, int status) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .timeout(Duration.ofSeconds(15)).header("Authorization", tokens.get(user));
        if (body != null) {
            request.header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(body)));
        }
        var response = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(status, response.statusCode());
        if (path.startsWith(ROOT)) {
            var headers = response.headers();
            assertEquals("no-store", headers.firstValue("Cache-Control").orElseThrow());
            assertTrue(headers.firstValue("Retry-After").isEmpty());
            assertTrue(headers.firstValue("WWW-Authenticate").isEmpty());
            assertEquals(status == 202, headers.firstValue("Location").isPresent());
        }
        return response;
    }

    private Accepted submit(int user, int marker) throws Exception {
        var response = send(user, MATRIX, new MatrixJobRequest(CIRCULANT, 64, marker, STANDARD_1), 202);
        var json = mapper.readTree(response.body());
        assertEquals(2, json.size());
        assertEquals("MATRIX_VERIFICATION", json.get("jobType").asString());
        UUID id = UUID.fromString(json.get("jobId").asString());
        assertEquals(ROOT + id, response.headers().firstValue("Location").orElseThrow());
        return new Accepted(user, marker, id);
    }

    private void reject(int user, int marker, int status, String code) throws Exception {
        var response = send(user, MATRIX, new MatrixJobRequest(CIRCULANT, 64, marker, STANDARD_1), status);
        var json = mapper.readTree(response.body());
        assertEquals(2, json.size());
        assertEquals(code, json.get("code").asString());
        assertFalse(json.get("message").asString().isBlank());
    }

    private void poll(Accepted job, String status) throws Exception {
        var json = mapper.readTree(send(job.user(), ROOT + job.id(), null, 200).body());
        assertEquals(job.id().toString(), json.get("jobId").asString());
        assertEquals(status, json.get("status").asString());
        assertFalse(json.has("ownerId") || json.has("error"));
        assertEquals("SUCCEEDED".equals(status), json.has("result"));
        if (json.has("result")) {
            var result = json.get("result");
            assertEquals(job.marker(), result.get("vectorsVerified").asInt());
            assertEquals(64, result.get("dimension").asInt());
            assertEquals("CIRCULANT", result.get("matrixType").asString());
            assertTrue(result.get("allMatched").asBoolean());
        }
    }

    private void crossOwnerPoll(List<Accepted> accepted) throws Exception {
        byte[] unknown = send(9, ROOT + UUID.randomUUID(), null, 404).body();
        var error = mapper.readTree(unknown);
        assertEquals(2, error.size());
        assertEquals("JOB_NOT_FOUND", error.get("code").asString());
        assertEquals("The requested job was not found.", error.get("message").asString());
        race(8, BATCH, i -> {
            var job = accepted.get(i / 2);
            if (i % 2 == 0) {
                poll(job, controls.active.get() == 0 ? "SUCCEEDED" : job.marker() <= 2 ? "RUNNING" : "QUEUED");
            } else {
                var response = send((job.user() + 1) % 10, ROOT + job.id(), null, 404);
                assertTrue(Arrays.equals(unknown, response.body()), "Foreign job was distinguishable");
            }
            return i;
        });
    }

    private JsonNode api(String path, Object body) throws Exception {
        return mapper.readTree(send(0, "/api/v1/" + path, body, 200).body());
    }

    private String randomInput(int length) {
        byte[] bytes = new byte[length];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }

    private void verifySynchronousApis() throws Exception {
        api("status", null);
        long owner = owners.getFirst();
        assertEquals(owner, api("users/me", null).get("id").asLong());
        String key = randomInput(16);
        String input = randomInput(32);
        String aad = randomInput(8);
        var encrypted = api("crypto/encrypt", new EncryptRequest(key, input, aad));
        var decrypted = api("crypto/decrypt", new DecryptRequest(key, encrypted.get("payloadBase64").asString(), aad));
        assertTrue(input.equals(decrypted.get("plaintextBase64").asString()), "Round trip failed");
        var statistics = api("crypto/statistics", null);
        assertEquals(2, statistics.get("totalOperations").asInt());
        assertEquals(1, statistics.get("encryptionCount").asInt());
        assertEquals(1, statistics.get("decryptionCount").asInt());
        var history = api("crypto/operations", null);
        assertEquals(2, history.get("totalElements").asInt());
        assertEquals(2, history.get("operations").size());
        assertEquals(1, operations.countByUserIdAndOperationType(owner, ENCRYPT));
        assertEquals(1, operations.countByUserIdAndOperationType(owner, DECRYPT));
    }
}
