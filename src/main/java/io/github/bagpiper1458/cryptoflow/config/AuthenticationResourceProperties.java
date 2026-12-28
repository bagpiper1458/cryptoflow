package io.github.bagpiper1458.cryptoflow.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "cryptoflow.resources.authentication")
public record AuthenticationResourceProperties(
    @DefaultValue("4") @Min(1) @Max(AuthenticationResourceProperties.MAX_OPERATIONS)
    int maxConcurrentPasswordOperations
) {
    private static final int MAX_OPERATIONS = 32;

    public AuthenticationResourceProperties {
        if (maxConcurrentPasswordOperations < 1 || maxConcurrentPasswordOperations > MAX_OPERATIONS) {
            throw new IllegalArgumentException(
                "max-concurrent-password-operations must be between 1 and " + MAX_OPERATIONS
            );
        }
    }
}
