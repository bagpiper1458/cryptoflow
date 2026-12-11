package io.github.bagpiper1458.cryptoflow.dto.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record LoginRequest(

    @NotNull
    @Size(min = 1, max = 64)
    String username,

    @NotNull
    @Size(min = 1, max = 72)
    String password

) {

    @Override
    public String toString() {
        return "LoginRequest[REDACTED]";
    }
}