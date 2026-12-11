package io.github.bagpiper1458.cryptoflow.service;

import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterResponse;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.exception.DuplicateUsernameException;
import io.github.bagpiper1458.cryptoflow.exception.InvalidRegistrationException;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.Objects;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {

        this.userRepository =
            Objects.requireNonNull(userRepository);

        this.passwordEncoder =
            Objects.requireNonNull(passwordEncoder);
    }

    public RegisterResponse register(RegisterRequest request) {
        validateRegistration(request);

        String username = request.username()
            .toLowerCase(Locale.ROOT);

        if (userRepository.existsByUsername(username)) {
            throw new DuplicateUsernameException();
        }

        String passwordHash =
            passwordEncoder.encode(request.password());

        User user = new User(
            username,
            passwordHash,
            LocalDateTime.now(ZoneOffset.UTC)
        );

        User saved;

        try {
            saved = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException exception) {
            // Handle concurrent registration attempts.
            if (userRepository.existsByUsername(username)) {
                throw new DuplicateUsernameException();
            }

            throw exception;
        }

        return new RegisterResponse(
            saved.getId(),
            saved.getUsername(),
            saved.getCreatedAt()
        );
    }

    private void validateRegistration(RegisterRequest request) {
        if (request == null
                || request.username() == null
                || request.password() == null
                || !request.username().matches(
                    "[a-zA-Z0-9_]{3,64}"
                )) {

            throw new InvalidRegistrationException();
        }

        String password = request.password();

        int characterCount = password.codePointCount(
            0, password.length()
        );

        if (characterCount < 15
                || !StandardCharsets.UTF_8
                    .newEncoder()
                    .canEncode(password)
                || password.getBytes(
                    StandardCharsets.UTF_8
                ).length > 72
                || password.indexOf('\0') >= 0) {

            throw new InvalidRegistrationException();
        }
    }
}