package io.github.bagpiper1458.cryptoflow.config;

import java.time.Duration;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Capacity and shutdown limits for the dedicated job workers.
 * The canonical constructor enforces the same limits outside Spring.
 */
@Validated
@ConfigurationProperties(prefix = "cryptoflow.jobs.execution")
public record JobProperties(
    @DefaultValue("2") @Min(1) @Max(JobProperties.MAX_WORKERS) int workerCount,
    @DefaultValue("16") @Min(1) @Max(JobProperties.MAX_QUEUE_CAPACITY) int queueCapacity,
    @DefaultValue("30s") @NotNull Duration shutdownGracePeriod,
    @DefaultValue("5s") @NotNull Duration shutdownFinalWait
) {
    private static final int MAX_WORKERS = 32;
    private static final int MAX_QUEUE_CAPACITY = 256;

    public JobProperties {
        if (workerCount < 1 || workerCount > MAX_WORKERS) {
            throw new IllegalArgumentException("worker-count must be between 1 and " + MAX_WORKERS);
        }
        if (queueCapacity < 1 || queueCapacity > MAX_QUEUE_CAPACITY) {
            throw new IllegalArgumentException(
                "queue-capacity must be between 1 and " + MAX_QUEUE_CAPACITY
            );
        }
        validateDuration("shutdown-grace-period", shutdownGracePeriod, 120);
        validateDuration("shutdown-final-wait", shutdownFinalWait, 30);
    }

    private static void validateDuration(String name, Duration value, int maxSeconds) {
        if (value == null || value.compareTo(Duration.ofMillis(1)) < 0
                || value.compareTo(Duration.ofSeconds(maxSeconds)) > 0) {
            throw new IllegalArgumentException(
                name + " must be between 1ms and " + maxSeconds + "s"
            );
        }
    }
}
