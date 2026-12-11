package io.github.bagpiper1458.cryptoflow.dto.crypto;

public record OperationStatisticsResponse(
    long totalOperations,
    long encryptionCount,
    long decryptionCount
) {}