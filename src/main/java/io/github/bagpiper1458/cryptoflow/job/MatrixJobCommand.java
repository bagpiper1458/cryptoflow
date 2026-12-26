package io.github.bagpiper1458.cryptoflow.job;

import java.util.Objects;

/** Only named, server-generated workloads are accepted. */
public record MatrixJobCommand(MatrixType matrixType, int dimension, int vectorCount, Fixture fixture) {

    public enum MatrixType { TOEPLITZ, CIRCULANT }
    public enum Fixture { STANDARD_1, IDENTITY }

    public MatrixJobCommand {
        Objects.requireNonNull(matrixType, "matrixType");
        Objects.requireNonNull(fixture, "fixture");
        if (dimension != 64 && dimension != 128 && dimension != 256 && dimension != 512) {
            throw new IllegalArgumentException("Unsupported matrix dimension");
        }
        if (vectorCount < 1 || vectorCount > 256) {
            throw new IllegalArgumentException("Vector count must be between 1 and 256");
        }
    }
}
