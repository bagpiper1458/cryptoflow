package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.bagpiper1458.cryptoflow.config.JobProperties;
import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.TestUsers;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JobRateLimiterTest.FixedWindowClock;

import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.*;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture.IDENTITY;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType.TOEPLITZ;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockingDetails;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({MariaDbTestConfiguration.class, TestUsers.class, FixedWindowClock.class,
    JobApiConcurrencyIntegrationTest.Controls.class})
class JobApiConcurrencyIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Controls {
        final AtomicLong ticks = new AtomicLong();
        final JobRegistry registry = new JobRegistry(Clock.systemUTC(), ticks::get);
        final MatrixJobProcessor processor = new MatrixJobProcessor(ticks::get);
        final BoundedJobExecutor pool = new BoundedJobExecutor(
            new JobProperties(1, 1, Duration.ofMillis(20), Duration.ofSeconds(3)));
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch stopping = new CountDownLatch(1);

        @Bean
        @Primary
        JobService controlledJobs() {
            return new JobService(pool, registry, (command, start) -> {
                switch (command.vectorCount()) {
                    case 2 -> {
                        entered.countDown();
                        assertTrue(release.await(20, TimeUnit.SECONDS));
                    }
                    case 3 -> throw new TimeoutException();
                    case 4 -> {
                        stopping.countDown();
                        assertTrue(new CountDownLatch(1).await(20, TimeUnit.SECONDS));
                    }
                    default -> { }
                }
                return processor.verify(command, start);
            }, pool::submit);
        }
    }

    @Autowired private Controls controls;
    @Autowired private JobService jobs;
    @Autowired private MockMvc mvc;
    @Autowired private TestUsers users;
    @Autowired private CryptoOperationRepository operations;
    @MockitoSpyBean private JwtDecoder decoder;
    @MockitoSpyBean private UserRepository accounts;

    @AfterEach
    void cleanup() {
        controls.release.countDown();
        jobs.shutdown();
        assertTrue(controls.pool.isTerminated());
        users.cleanup();
    }

    private ResultActions submit(String bearer, int vectors) throws Exception {
        return mvc.perform(post(MATRIX).header("Authorization", bearer)
            .contentType("application/json").content(BODY.replace(":2,", ":" + vectors + ",")))
            .andExpect(header().string("Cache-Control", "no-store"));
    }

    private String accepted(String bearer, int vectors) throws Exception {
        return submit(bearer, vectors).andExpect(status().isAccepted())
            .andExpect(jsonPath("$.status").doesNotHaveJsonPath())
            .andReturn().getResponse().getHeader("Location");
    }

    private ResultActions poll(String bearer, String location) throws Exception {
        return mvc.perform(get(location).header("Authorization", bearer))
            .andExpect(header().string("Cache-Control", "no-store"));
    }

    private JobSnapshot complete(long owner, String location) {
        UUID id = UUID.fromString(location.substring(ROOT.length()));
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (deadline - System.nanoTime() > 0) {
            var snapshot = jobs.findOwned(owner, id).orElseThrow();
            if (snapshot.completedAt() != null) {
                return snapshot;
            }
            Thread.yield();
        }
        throw new AssertionError("Job completion not observed");
    }

    @Test
    void realRequestsPreserveAdmissionAndOwnershipThroughOneExecutorLifecycle() throws Exception {
        long owner = users.create();
        long other = users.create();
        String first = users.bearer(owner);
        String second = users.bearer(other);
        long before = operations.count();

        checkFullRegistryAndRetention(owner, first);
        checkRateRace(users.bearer(users.create()));
        String running = accepted(first, 2);
        assertTrue(controls.entered.await(5, TimeUnit.SECONDS));
        String queued = accepted(first, 1);
        poll(first, running).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RUNNING"));
        poll(first, queued).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("QUEUED"));
        submit(first, 1).andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value("JOB_ACTIVE_LIMIT_EXCEEDED"));
        for (int i = 0; i < 3; i++) {
            submit(second, 1).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("JOB_SERVICE_UNAVAILABLE"));
        }
        controls.release.countDown();
        assertEquals(JobStatus.SUCCEEDED, complete(owner, running).status());
        assertEquals(JobStatus.SUCCEEDED, complete(owner, queued).status());

        // Three rejected reservations must not consume either active slot.
        String success = accepted(second, 1);
        assertTrue(complete(other, success).result().allMatched());
        String failed = accepted(second, 3);
        assertEquals(JobStatus.FAILED, complete(other, failed).status());
        poll(second, failed).andExpect(status().isOk())
            .andExpect(jsonPath("$.error.code").value("EXECUTION_TIMEOUT"))
            .andExpect(jsonPath("$.result").doesNotHaveJsonPath());

        String missing = poll(first, ROOT + UUID.randomUUID()).andExpect(status().isNotFound())
            .andReturn().getResponse().getContentAsString();
        poll(first, success).andExpect(status().isNotFound()).andExpect(content().string(missing));
        controls.ticks.addAndGet(Duration.ofMinutes(5).toNanos());
        poll(second, success).andExpect(status().isNotFound()).andExpect(content().string(missing));

        String interrupted = accepted(first, 4);
        assertTrue(controls.stopping.await(5, TimeUnit.SECONDS));
        String drained = accepted(first, 1);
        jobs.shutdown();
        for (String path : new String[] {interrupted, drained}) {
            poll(first, path).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.completedAt").exists())
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.error").doesNotHaveJsonPath());
        }
        submit(second, 1).andExpect(status().isServiceUnavailable())
            .andExpect(jsonPath("$.code").value("JOB_SERVICE_UNAVAILABLE"));
        assertEquals(before, operations.count());
        checkPreAuthenticationLimit(first);
    }

    private void checkPreAuthenticationLimit(String bearer) throws Exception {
        // The earlier requests have already consumed part of the global window.
        int remaining = 0;
        while (remaining <= 120) {
            int code = mvc.perform(post(MATRIX)).andReturn().getResponse().getStatus();
            if (code == 429) {
                break;
            }
            assertEquals(401, code);
            remaining++;
        }
        assertTrue(remaining > 0 && remaining < 120);
        var decoding = mockingDetails(decoder);
        var lookups = mockingDetails(accounts);
        int decoded = decoding.getInvocations().size();
        int queried = lookups.getInvocations().size();
        assertTrue(decoded > 0 && queried > 0);
        submit(bearer, 1).andExpect(status().isTooManyRequests())
            .andExpect(header().string("Retry-After", "60"))
            .andExpect(jsonPath("$.code").value("JOB_RATE_LIMIT_EXCEEDED"));
        assertEquals(decoded, decoding.getInvocations().size());
        assertEquals(queried, lookups.getInvocations().size());
        poll(bearer, ROOT + UUID.randomUUID()).andExpect(status().isNotFound());
        assertTrue(decoding.getInvocations().size() > decoded);
        assertTrue(lookups.getInvocations().size() > queried);
    }

    private void checkFullRegistryAndRetention(long owner, String bearer) throws Exception {
        var reservations = new ArrayList<JobRegistry.Ticket>();
        try {
            for (int i = 0; i < 256; i++) {
                reservations.add(controls.registry.reserve(10000L + i));
            }
            submit(bearer, 1).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("JOB_SERVICE_UNAVAILABLE"));
        } finally {
            reservations.forEach(controls.registry::reject);
        }

        var command = new MatrixJobCommand(TOEPLITZ, 64, 1, IDENTITY);
        for (int i = 0; i < 32; i++) {
            UUID id = jobs.submit(owner, command);
            assertEquals(JobStatus.SUCCEEDED, complete(owner, ROOT + id).status());
        }
        submit(bearer, 1).andExpect(status().isTooManyRequests())
            .andExpect(jsonPath("$.code").value("JOB_RETAINED_LIMIT_EXCEEDED"));
        controls.ticks.addAndGet(Duration.ofMinutes(5).toNanos());
    }

    private void checkRateRace(String bearer) throws Exception {
        for (int i = 0; i < 8; i++) {
            submit(bearer, 0).andExpect(status().isBadRequest());
        }
        var barrier = new CyclicBarrier(4);
        var workers = Executors.newFixedThreadPool(4);
        var calls = new ArrayList<Future<Integer>>();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            for (int i = 0; i < 4; i++) {
                calls.add(workers.submit(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    return submit(bearer, 0).andReturn().getResponse().getStatus();
                }));
            }
            int admitted = 0;
            for (var call : calls) {
                int status = call.get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
                if (status == 400) {
                    admitted++;
                } else {
                    assertEquals(429, status);
                }
            }
            assertEquals(2, admitted);
        } finally {
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(5, TimeUnit.SECONDS));
        }
    }
}
