package io.github.bagpiper1458.cryptoflow.exception;

/**
 * Indicates invalid input supplied to a cryptographic API.
 */
public class InvalidCryptoInputException
    extends RuntimeException {

    public InvalidCryptoInputException(String message) {
        super(message);
    }
}