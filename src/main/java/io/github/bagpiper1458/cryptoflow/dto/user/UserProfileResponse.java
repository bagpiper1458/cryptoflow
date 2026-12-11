package io.github.bagpiper1458.cryptoflow.dto.user;

import java.time.Instant;

public record UserProfileResponse(
    Long id,
    String username,
    Instant createdAt
) {}