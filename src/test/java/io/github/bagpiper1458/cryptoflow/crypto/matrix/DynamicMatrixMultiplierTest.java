package io.github.bagpiper1458.cryptoflow.crypto.matrix;

class DynamicMatrixMultiplierTest
        extends MatrixMultiplierContractTest {

    @Override
    protected MatrixMultiplier createMultiplier() {
        return new DynamicMatrixMultiplier();
    }
}