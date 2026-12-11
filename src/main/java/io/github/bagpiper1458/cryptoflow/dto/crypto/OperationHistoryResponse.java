package io.github.bagpiper1458.cryptoflow.dto.crypto;

import java.util.List;

public record OperationHistoryResponse(
    List<OperationResponse> operations,
    int page,
    int size,
    long totalElements,
    int totalPages,
    boolean hasNext
) {}