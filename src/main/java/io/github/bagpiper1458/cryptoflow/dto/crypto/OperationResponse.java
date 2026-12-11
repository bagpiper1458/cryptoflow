package io.github.bagpiper1458.cryptoflow.dto.crypto;

import java.time.Instant;

import io.github.bagpiper1458.cryptoflow.entity.OperationType;

public record OperationResponse(
    Long id,
    OperationType operationType,
    Instant createdAt
) {}