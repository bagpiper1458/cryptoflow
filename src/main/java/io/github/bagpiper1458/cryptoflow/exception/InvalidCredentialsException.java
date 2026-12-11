package io.github.bagpiper1458.cryptoflow.exception;

public class InvalidCredentialsException
        extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid username or password.");
    }
}