package io.github.bagpiper1458.cryptoflow.exception;

public class DuplicateUsernameException
        extends RuntimeException {

    public DuplicateUsernameException() {
        super("Username already exists.");
    }
}