package io.github.bagpiper1458.cryptoflow.config;

import java.time.Duration;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.task.AsyncTaskExecutor;

import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;

class JobExecutionConfigurationTest {

    private static final String PREFIX = "cryptoflow.jobs.execution.";
    private static final Duration ONE_SECOND = Duration.ofSeconds(1);

    private final ApplicationContextRunner boot = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(TaskExecutionAutoConfiguration.class));

    private final ApplicationContextRunner jobs =
        boot.withUserConfiguration(JobExecutionConfiguration.class);

    @Test
    void shouldBindDefaultsAndRegisterDedicatedSingleton() {
        jobs.run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(BoundedJobExecutor.class);
            assertEquals(new JobProperties(2, 16, Duration.ofSeconds(30), Duration.ofSeconds(5)),
                context.getBean(JobProperties.class));
            var executor = context.getBean(BoundedJobExecutor.class);
            assertSame(executor, context.getBean(BoundedJobExecutor.class));
            assertFalse(executor.isShutdown());
        });
    }

    @ParameterizedTest
    @CsvSource({
        "1, 1, 1, 1",
        "3, 7, 2000, 250",
        "32, 256, 120000, 30000"
    })
    void shouldBindCustomValuesIncludingBothLimits(int workers, int capacity,
                                                   int graceMillis, int finalMillis) {
        jobs.withPropertyValues(
            PREFIX + "worker-count=" + workers,
            PREFIX + "queue-capacity=" + capacity,
            PREFIX + "shutdown-grace-period=" + graceMillis + "ms",
            PREFIX + "shutdown-final-wait=" + finalMillis + "ms"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            assertEquals(new JobProperties(workers, capacity,
                Duration.ofMillis(graceMillis), Duration.ofMillis(finalMillis)),
                context.getBean(JobProperties.class));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "worker-count=-1", "worker-count=0", "worker-count=33",
        "queue-capacity=-1", "queue-capacity=0", "queue-capacity=257",
        "shutdown-grace-period=-1s", "shutdown-grace-period=0s",
        "shutdown-grace-period=999us", "shutdown-grace-period=120001ms",
        "shutdown-final-wait=-1s", "shutdown-final-wait=0ms",
        "shutdown-final-wait=999us", "shutdown-final-wait=30001ms"
    })
    void shouldRejectOutOfRangeConfiguration(String setting) {
        jobs.withPropertyValues(PREFIX + setting).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                .hasRootCauseInstanceOf(IllegalArgumentException.class)
                .hasStackTraceContaining(setting.substring(0, setting.indexOf('=')));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"worker-count=invalid", "shutdown-final-wait=invalid"})
    void shouldRejectMalformedValues(String setting) {
        jobs.withPropertyValues(PREFIX + setting).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                .hasStackTraceContaining(PREFIX + setting.substring(0, setting.indexOf('=')));
        });
    }

    @Test
    void shouldEnforceAllLimitsOnDirectConstruction() {
        for (int workers : new int[]{-1, 0, 33}) {
            assertThrows(IllegalArgumentException.class,
                () -> new JobProperties(workers, 1, ONE_SECOND, ONE_SECOND));
        }
        for (int capacity : new int[]{-1, 0, 257}) {
            assertThrows(IllegalArgumentException.class,
                () -> new JobProperties(1, capacity, ONE_SECOND, ONE_SECOND));
        }
        for (Duration invalid : new Duration[]{null, Duration.ZERO, Duration.ofSeconds(-1),
                Duration.ofNanos(999_999), Duration.ofSeconds(Long.MAX_VALUE)}) {
            assertThrows(IllegalArgumentException.class,
                () -> new JobProperties(1, 1, invalid, ONE_SECOND));
            assertThrows(IllegalArgumentException.class,
                () -> new JobProperties(1, 1, ONE_SECOND, invalid));
        }
        assertThrows(IllegalArgumentException.class,
            () -> new JobProperties(1, 1, Duration.ofSeconds(120, 1), ONE_SECOND));
        assertThrows(IllegalArgumentException.class,
            () -> new JobProperties(1, 1, ONE_SECOND, Duration.ofSeconds(30, 1)));
    }

    @Test
    void shouldPreserveBootApplicationTaskExecutor() {
        boot.run(control -> {
            AsyncTaskExecutor original =
                control.getBean("applicationTaskExecutor", AsyncTaskExecutor.class);
            jobs.run(context -> {
                AsyncTaskExecutor application =
                    context.getBean("applicationTaskExecutor", AsyncTaskExecutor.class);
                assertEquals(original.getClass(), application.getClass());
                assertSame(application, context.getBean(Executor.class));
                assertFalse(Executor.class.isInstance(context.getBean(BoundedJobExecutor.class)));
            });
        });
    }

    @Test
    void shouldShutdownLiveWorkersOnContextDestruction() {
        jobs.run(context -> {
            var executor = context.getBean(BoundedJobExecutor.class);
            executor.submit(() -> {}).await(Duration.ofSeconds(5));
            assertFalse(executor.isShutdown());
            context.close();
            assertTrue(executor.isShutdown());
            assertTrue(executor.isTerminated());
            assertThrows(RejectedExecutionException.class, () -> executor.submit(() -> {}));
        });
    }
}
