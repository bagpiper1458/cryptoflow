package io.github.bagpiper1458.cryptoflow.dto.job;

import io.swagger.v3.oas.annotations.media.Schema;

import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.Fixture;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
    requiredProperties = {"matrixType", "dimension", "vectorCount", "fixtureId"})
public record MatrixJobRequest(
    MatrixType matrixType,
    Integer dimension,
    @Schema(minimum = "1", maximum = "256") Integer vectorCount,
    Fixture fixtureId
) {
    public MatrixJobCommand toCommand() {
        return new MatrixJobCommand(matrixType, dimension, vectorCount, fixtureId);
    }
}
