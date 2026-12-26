package io.github.bagpiper1458.cryptoflow.job;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.DestructionAwareBeanPostProcessor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.bagpiper1458.cryptoflow.config.JobExecutionConfiguration;
import io.github.bagpiper1458.cryptoflow.job.JobService.SubmissionRejected;

import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture.*;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class JobServiceIntegrationTest {

    private static final MatrixJobCommand COMMAND = new MatrixJobCommand(TOEPLITZ, 64, 3, STANDARD_1);
    private static final Duration WAIT = Duration.ofSeconds(10);
    private final ApplicationContextRunner context = new ApplicationContextRunner()
        .withUserConfiguration(JobExecutionConfiguration.class, JobService.class);

    @Test
    void actualSpringServiceVerifiesBothWorkloadsAndSeparatesOwners() {
        context.run(beans -> {
            assertThat(beans).hasNotFailed().hasSingleBean(JobService.class)
                .hasSingleBean(BoundedJobExecutor.class);
            var service = beans.getBean(JobService.class);
            UUID first = service.submit(1, COMMAND);
            UUID second = service.submit(2, new MatrixJobCommand(CIRCULANT, 128, 1, IDENTITY));
            assertNotEquals(first, second);
            assertTrue(service.findOwned(2, first).isEmpty());
            assertTrue(service.findOwned(1, second).isEmpty());
            long deadline = System.nanoTime() + WAIT.toNanos();
            assertEquals(new MatrixJobResult(TOEPLITZ, 64, 3, true),
                completed(service, 1, first, deadline).result());
            assertEquals(new MatrixJobResult(CIRCULANT, 128, 1, true),
                completed(service, 2, second, deadline).result());
        });
    }

    @Test
    void twoWorkersCanVerifyIndependentJobsAtTheSameTime() {
        context.run(beans -> {
            var executor = beans.getBean(BoundedJobExecutor.class);
            var registry = new JobRegistry(Clock.systemUTC(), System::nanoTime);
            var processor = new MatrixJobProcessor(System::nanoTime);
            var started = new CountDownLatch(2);
            var release = new CountDownLatch(1);
            var service = new JobService(executor, registry, (command, start) -> {
                started.countDown();
                assertTrue(release.await(15, TimeUnit.SECONDS));
                return processor.verify(command, start);
            }, executor::submit);
            try {
                UUID first = service.submit(1, COMMAND);
                UUID second = service.submit(2, COMMAND);
                assertTrue(started.await(WAIT.toNanos(), TimeUnit.NANOSECONDS));
                assertEquals(RUNNING, service.findOwned(1, first).orElseThrow().status());
                assertEquals(RUNNING, service.findOwned(2, second).orElseThrow().status());
                assertTrue(service.findOwned(1, second).isEmpty());
                release.countDown();
                long deadline = System.nanoTime() + WAIT.toNanos();
                assertTrue(completed(service, 1, first, deadline).result().allMatched());
                assertTrue(completed(service, 2, second, deadline).result().allMatched());
            } finally {
                release.countDown();
                service.shutdown();
            }
        });
    }

    @Test
    void springDestroysServiceAndConsumesReportBeforeExecutorDestroyMethod() {
        var service = new AtomicReference<JobService>();
        var queued = new AtomicReference<UUID>();
        var interrupted = new AtomicBoolean();
        var stoppedBeforeDestroy = new AtomicBoolean();
        var consumedBeforeDestroy = new AtomicBoolean();
        var entered = new CountDownLatch(1);
        var exit = new CountDownLatch(1);

        var observer = new DestructionAwareBeanPostProcessor() {
            @Override
            public void postProcessBeforeDestruction(Object bean, String name) {
                if (bean instanceof BoundedJobExecutor pool) {
                    stoppedBeforeDestroy.set(pool.isShutdown() && pool.isTerminated());
                    // Observe explicit reconciliation before any lookup can poll the cancelled handle.
                    Object registry = ReflectionTestUtils.getField(service.get(), "registry");
                    consumedBeforeDestroy.set(ReflectionTestUtils.getField(registry, "drainedAt") != null);
                }
            }
        };
        try {
            context.withPropertyValues("cryptoflow.jobs.execution.worker-count=1",
                    "cryptoflow.jobs.execution.shutdown-grace-period=10ms")
                .withInitializer(ctx -> ctx.getBeanFactory().addBeanPostProcessor(observer))
                .run(beans -> {
                    service.set(beans.getBean(JobService.class));
                    var executor = beans.getBean(BoundedJobExecutor.class);
                    executor.submit(() -> {
                        entered.countDown();
                        try {
                            assertTrue(exit.await(15, TimeUnit.SECONDS));
                        } catch (InterruptedException stop) {
                            interrupted.set(true);
                            Thread.currentThread().interrupt();
                        }
                    });
                    assertTrue(entered.await(WAIT.toNanos(), TimeUnit.NANOSECONDS));
                    queued.set(service.get().submit(1, COMMAND));
                    assertEquals(QUEUED, service.get().findOwned(1, queued.get()).orElseThrow().status());
                });
        } finally {
            exit.countDown();
        }
        assertTrue(interrupted.get());
        assertTrue(stoppedBeforeDestroy.get());
        assertTrue(consumedBeforeDestroy.get());
        assertEquals(CANCELLED, service.get().findOwned(1, queued.get()).orElseThrow().status());
        assertEquals(JobService.Rejection.SHUTDOWN,
            assertThrows(SubmissionRejected.class, () -> service.get().submit(1, COMMAND)).reason());
    }

    private static JobSnapshot completed(JobService service, long owner, UUID id, long deadline) {
        while (deadline - System.nanoTime() > 0) {
            var snapshot = service.findOwned(owner, id).orElseThrow();
            if (snapshot.completedAt() != null) {
                assertEquals(SUCCEEDED, snapshot.status());
                assertNotNull(snapshot.startedAt());
                assertEquals(snapshot.completedAt().plusSeconds(300), snapshot.expiresAt());
                return snapshot;
            }
            Thread.yield();
        }
        throw new AssertionError("No terminal snapshot before the test deadline");
    }
}
