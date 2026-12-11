package io.github.bagpiper1458.cryptoflow.exception;

public class InvalidRegistrationException
        extends RuntimeException {

    public InvalidRegistrationException() {
        super("Invalid registration input.");
    }
}