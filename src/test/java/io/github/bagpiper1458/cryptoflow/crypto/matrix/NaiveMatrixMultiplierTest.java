package io.github.bagpiper1458.cryptoflow.crypto.matrix;

class NaiveMatrixMultiplierTest
        extends MatrixMultiplierContractTest {

    @Override
    protected MatrixMultiplier createMultiplier() {
        return new NaiveMatrixMultiplier();
    }
}