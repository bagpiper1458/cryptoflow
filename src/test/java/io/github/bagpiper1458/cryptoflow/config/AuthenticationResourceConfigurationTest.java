package io.github.bagpiper1458.cryptoflow.config;

import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Executor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;
import io.github.bagpiper1458.cryptoflow.service.AuthService;
import io.github.bagpiper1458.cryptoflow.service.LoginService;
import io.github.bagpiper1458.cryptoflow.service.PasswordWorkLimiter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class AuthenticationResourceConfigurationTest {

    private static final String PROPERTY =
        "cryptoflow.resources.authentication.max-concurrent-password-operations";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withUserConfiguration(PasswordConfiguration.class);

    @Configuration(proxyBeanMethods = false)
    static class EmptyConfiguration {}

    @Test
    void bindsDefaultWithoutRegisteringAnyExecutionInfrastructure() {
        runner.run(context -> {
            assertThat(context).hasNotFailed()
                .hasSingleBean(AuthenticationResourceProperties.class)
                .doesNotHaveBean(Executor.class)
                .doesNotHaveBean(BlockingQueue.class)
                .doesNotHaveBean(TaskScheduler.class);
            // Spring's own configuration import registry also implements Queue.
            new ApplicationContextRunner().withUserConfiguration(EmptyConfiguration.class).run(control -> {
                assertThat(control).hasNotFailed();
                assertThat(context.getBeanNamesForType(Queue.class))
                    .containsExactlyInAnyOrder(control.getBeanNamesForType(Queue.class));
            });
            assertEquals(4, context.getBean(AuthenticationResourceProperties.class)
                .maxConcurrentPasswordOperations());
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 7, 32})
    void bindsValidCapacityIncludingBothBoundaries(int capacity) {
        runner.withPropertyValues(PROPERTY + "=" + capacity).run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(PasswordWorkLimiter.class);
            assertEquals(capacity, context.getBean(AuthenticationResourceProperties.class)
                .maxConcurrentPasswordOperations());
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "33", "invalid", "1.5"})
    void rejectsInvalidConfigurationAtStartup(String value) {
        runner.withPropertyValues(PROPERTY + "=" + value).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasStackTraceContaining(
                "max-concurrent-password-operations");
        });
    }

    @Test
    void enforcesRangeOutsideSpring() {
        for (int invalid : new int[]{Integer.MIN_VALUE, -1, 0, 33, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class, () -> new AuthenticationResourceProperties(invalid));
        }
    }

    @Test
    void bothServicesDependOnOneSingletonAndRetainTheOriginalBCryptEncoder() {
        runner.withBean(UserRepository.class, () -> mock(UserRepository.class))
            .withBean(JwtTokenService.class, () -> mock(JwtTokenService.class))
            .withUserConfiguration(AuthService.class, LoginService.class)
            .run(context -> {
                assertThat(context).hasNotFailed().hasSingleBean(AuthService.class)
                    .hasSingleBean(LoginService.class).hasSingleBean(PasswordEncoder.class)
                    .hasSingleBean(PasswordWorkLimiter.class);
                var limiter = context.getBean(PasswordWorkLimiter.class);
                assertSame(limiter, context.getBean(PasswordWorkLimiter.class));
                assertThat(context.getBeanFactory().getDependentBeans("passwordWorkLimiter"))
                    .contains(context.getBeanNamesForType(AuthService.class)[0],
                        context.getBeanNamesForType(LoginService.class)[0]);

                var encoder = context.getBean(PasswordEncoder.class);
                assertInstanceOf(BCryptPasswordEncoder.class, encoder);
                String sample = UUID.randomUUID().toString();
                String encoded = limiter.encode(sample);
                assertTrue(encoded.startsWith("$2a$12$"));
                assertTrue(encoder.matches(sample, encoded));
                assertTrue(limiter.matches(sample, encoded));
            });
    }
}
