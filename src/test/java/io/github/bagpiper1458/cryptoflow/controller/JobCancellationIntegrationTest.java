package io.github.bagpiper1458.cryptoflow.controller;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.TestUsers;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor;
import io.github.bagpiper1458.cryptoflow.job.JobService;
import io.github.bagpiper1458.cryptoflow.job.QueuedTaskCancellationTest;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;

import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.*;
import static org.junit.jupiter.api.Assertions.*;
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
@Import({MariaDbTestConfiguration.class, TestUsers.class, JobCancellationIntegrationTest.Controls.class})
@DirtiesContext
class JobCancellationIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Controls {
        final AtomicLong ticks = new AtomicLong();
        final AtomicBoolean failNext = new AtomicBoolean();

        @Bean
        @Primary
        JobService controlledJobs(BoundedJobExecutor executor) {
            return QueuedTaskCancellationTest.controlledService(executor, ticks, failNext);
        }
    }

    private static final Duration WAIT = Duration.ofSeconds(15);
    @Autowired private TestUsers users;
    @Autowired private MockMvc mvc;
    @Autowired private Controls controls;
    @Autowired private BoundedJobExecutor executor;
    @Autowired private CryptoOperationRepository operations;

    @AfterEach
    void cleanup() {
        controls.failNext.set(false);
        users.cleanup();
    }

    private String submit(String token) throws Exception {
        var location = mvc.perform(post(MATRIX).header("Authorization", token)
                .contentType("application/json").content(BODY))
            .andExpect(status().isAccepted()).andReturn().getResponse().getHeader("Location");
        assertNotNull(location);
        return location;
    }

    private ResultActions cancel(String path, String token) throws Exception {
        return mvc.perform(post(path + "/cancel").header("Authorization", token)
                .header("X-Owner-Id", "1").header("X-User-Id", "1"))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().doesNotExist("Location"))
            .andExpect(header().doesNotExist("Retry-After"));
    }

    private String notFound(String path, String token) throws Exception {
        return cancel(path, token).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"))
            .andReturn().getResponse().getContentAsString();
    }

    private void withBlockedWorkers(org.junit.jupiter.api.function.Executable action) throws Throwable {
        var entered = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        Runnable blocker = () -> {
            entered.countDown();
            try {
                assertTrue(release.await(20, TimeUnit.SECONDS));
            } catch (InterruptedException interruption) {
                throw new AssertionError(interruption);
            }
        };
        var first = executor.submit(blocker);
        try (AutoCloseable finishFirst = () -> first.await(WAIT)) {
            var second = executor.submit(blocker);
            try (AutoCloseable finishSecond = () -> second.await(WAIT)) {
                try {
                    assertTrue(entered.await(10, TimeUnit.SECONDS));
                    action.execute();
                } finally {
                    release.countDown();
                }
            }
        } finally {
            release.countDown();
        }
    }

    @Test
    void onlyOwnerCanCancelAndRetriedResponseExpiresWithoutHistory() throws Throwable {
        long owner = users.create();
        String token = users.bearer(owner);
        String foreign = users.bearer(users.create());
        long before = operations.count();
        withBlockedWorkers(() -> {
            String path = submit(token);
            var missing = notFound(ROOT + UUID.randomUUID(), token);
            assertEquals(missing, notFound(path, foreign));
            mvc.perform(get(path).header("Authorization", token)).andExpect(jsonPath("$.status").value("QUEUED"));
            var original = cancel(path, token).andExpect(status().isOk())
                .andExpect(jsonPath("$.jobId").value(path.substring(ROOT.length())))
                .andExpect(jsonPath("$.jobType").value("MATRIX_VERIFICATION"))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.completedAt").exists())
                .andExpect(jsonPath("$.expiresAt").exists())
                .andExpect(jsonPath("$.startedAt").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.result").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.error").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.ownerId").doesNotHaveJsonPath())
                .andReturn().getResponse().getContentAsString();
            assertEquals(missing, notFound(path, foreign));
            mvc.perform(get(path).header("Authorization", token)).andExpect(content().string(original));
            mvc.perform(get("/api/v1/jobs?status=CANCELLED").header("Authorization", token))
                .andExpect(jsonPath("$.activeCount").value(0))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.jobs[0].jobId").value(path.substring(ROOT.length())));
            controls.ticks.addAndGet(Duration.ofMinutes(5).toNanos() - 1);
            cancel(path, token).andExpect(status().isOk()).andExpect(content().string(original));
            controls.ticks.incrementAndGet();
            assertEquals(missing, notFound(path, token));
        });
        assertEquals(before, operations.count());
        assertEquals(0, operations.countByUserId(owner));
    }

    @Test
    void actualExceptionalCompletionReturnsSafeFailureAndNoActiveJob() throws Throwable {
        String token = users.bearer(users.create());
        withBlockedWorkers(() -> {
            controls.failNext.set(true);
            String path = submit(token);
            cancel(path, token).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("JOB_OPERATION_FAILED"))
                .andExpect(jsonPath("$.message").value("Unable to process the job request."));
            mvc.perform(get(path).header("Authorization", token))
                .andExpect(jsonPath("$.status").value("FAILED"))
                .andExpect(jsonPath("$.error.code").value("EXECUTION_FAILED"));
            mvc.perform(get("/api/v1/jobs").header("Authorization", token))
                .andExpect(jsonPath("$.activeCount").value(0));
            cancel(path, token).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("JOB_NOT_CANCELLABLE"));
        });
    }

    @Test
    void rejectsInvalidRequestsBeforeMutatingTheTarget() throws Throwable {
        String token = users.bearer(users.create());
        withBlockedWorkers(() -> {
            String path = submit(token);
            cancel(ROOT + "1-1-1-1-1", token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
            for (var request : java.util.List.of(post(path + "/cancel?ownerId=1"),
                    post(path + "/cancel").content("{}"))) {
                mvc.perform(request.header("Authorization", token))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
            }
            for (var request : java.util.List.of(post(path + "/cancel").contentType("text/plain"),
                    post(path + "/cancel").header("Content-Encoding", "gzip"))) {
                mvc.perform(request.header("Authorization", token)).andExpect(status().isUnsupportedMediaType())
                    .andExpect(jsonPath("$.code").value("JOB_UNSUPPORTED_MEDIA_TYPE"));
            }
            cancel(path, token).andExpect(status().isOk());
        });
    }

    @Test
    @DirtiesContext
    void shutdownClosesCancellationAdmissionButPreservesExistingOutcomes() throws Throwable {
        var token = users.bearer(users.create());
        var done = new FutureTask<>(executor::shutdown);
        var caller = Thread.ofPlatform().unstarted(done);
        try {
            withBlockedWorkers(() -> {
                var cancelled = submit(token);
                var queued = submit(token);
                cancel(cancelled, token).andExpect(status().isOk());
                caller.start();
                long end = System.nanoTime() + WAIT.toNanos();
                while (!executor.isShutdown()) {
                    assertTrue(System.nanoTime() - end < 0);
                    Thread.onSpinWait();
                }
                cancel(queued, token).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("JOB_SERVICE_UNAVAILABLE"));
                cancel(cancelled, token).andExpect(status().isOk());
                notFound(ROOT + UUID.randomUUID(), token);
            });
            assertTrue(done.get(15, TimeUnit.SECONDS).terminated());
        } finally {
            if (caller.isAlive()) {
                assertTrue(caller.join(WAIT));
            }
        }
    }
}
