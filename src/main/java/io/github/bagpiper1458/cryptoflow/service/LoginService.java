package io.github.bagpiper1458.cryptoflow.service;

import io.github.bagpiper1458.cryptoflow.config.JwtConfiguration;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginResponse;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.exception.InvalidCredentialsException;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

@Service
public class LoginService {

    private final UserRepository userRepository;
    private final PasswordWorkLimiter passwordWorkLimiter;
    private final JwtTokenService jwtTokenService;

    private final String dummyPasswordHash;

    public LoginService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            PasswordWorkLimiter passwordWorkLimiter,
            JwtTokenService jwtTokenService) {

        this.userRepository =
            Objects.requireNonNull(userRepository);

        this.passwordWorkLimiter =
            Objects.requireNonNull(passwordWorkLimiter);

        this.jwtTokenService =
            Objects.requireNonNull(jwtTokenService);

        this.dummyPasswordHash = passwordEncoder.encode(
            UUID.randomUUID().toString()
        );
    }

    public LoginResponse login(LoginRequest request) {

        validateCredentials(request);

        String username = request.username()
            .toLowerCase(Locale.ROOT);

        User user = userRepository
            .findByUsername(username)
            .orElse(null);

        String passwordHash = user == null
            ? dummyPasswordHash
            : user.getPasswordHash();

        boolean passwordMatches = passwordWorkLimiter.matches(
            request.password(),
            passwordHash
        );

        if (user == null || !passwordMatches) {
            throw new InvalidCredentialsException();
        }

        String accessToken = jwtTokenService
            .generateAccessToken(user.getId());

        return new LoginResponse(
            accessToken,
            "Bearer",
            JwtConfiguration.ACCESS_TOKEN_TTL_SECONDS
        );
    }

    private void validateCredentials(LoginRequest request) {

        if (request == null
                || request.username() == null
                || request.password() == null
                || !request.username().matches(
                    "[a-zA-Z0-9_]{3,64}"
                )) {

            throw new InvalidCredentialsException();
        }

        String password = request.password();

        if (password.isEmpty()
                || !StandardCharsets.UTF_8
                    .newEncoder()
                    .canEncode(password)
                || password.getBytes(
                    StandardCharsets.UTF_8
                ).length > 72
                || password.indexOf('\0') >= 0) {

            throw new InvalidCredentialsException();
        }
    }
}
