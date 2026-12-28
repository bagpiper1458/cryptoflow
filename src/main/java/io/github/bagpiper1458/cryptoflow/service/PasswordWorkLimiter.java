package io.github.bagpiper1458.cryptoflow.service;

import java.util.Objects;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;

import org.springframework.security.crypto.password.PasswordEncoder;

import io.github.bagpiper1458.cryptoflow.config.AuthenticationResourceProperties;
import io.github.bagpiper1458.cryptoflow.exception.AuthenticationCapacityExceededException;

/** Shares one non-blocking budget across synchronous registration and login work. */
public final class PasswordWorkLimiter {

    private final PasswordEncoder encoder;
    private final Semaphore permits;

    public PasswordWorkLimiter(PasswordEncoder encoder, AuthenticationResourceProperties properties) {
        this.encoder = Objects.requireNonNull(encoder);
        this.permits = new Semaphore(properties.maxConcurrentPasswordOperations());
    }

    public String encode(CharSequence rawPassword) {
        return execute(() -> encoder.encode(rawPassword));
    }

    public boolean matches(CharSequence rawPassword, String encodedPassword) {
        return execute(() -> encoder.matches(rawPassword, encodedPassword));
    }

    private <T> T execute(Supplier<T> operation) {
        if (!permits.tryAcquire()) {
            throw new AuthenticationCapacityExceededException();
        }
        try {
            return operation.get();
        } finally {
            permits.release();
        }
    }
}
