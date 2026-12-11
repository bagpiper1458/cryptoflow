package io.github.bagpiper1458.cryptoflow.dto.auth;

import java.time.LocalDateTime;

public record RegisterResponse(
    Long id,
    String username,
    LocalDateTime createdAt
) {
}