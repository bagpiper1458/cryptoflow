package io.github.bagpiper1458.cryptoflow.job;

import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType;

/** A mismatch is a completed comparison, not an execution failure. */
public record MatrixJobResult(
    MatrixType matrixType,
    int dimension,
    int vectorsVerified,
    boolean allMatched
) {}
