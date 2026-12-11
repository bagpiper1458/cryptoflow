package io.github.bagpiper1458.cryptoflow.dto.auth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(

    @NotNull
    @Pattern(regexp = "[a-zA-Z0-9_]{3,64}")
    String username,

    @NotNull
    @Size(min = 15, max = 72)
    String password

) {

    @Override
    public String toString() {
        return "RegisterRequest[REDACTED]";
    }
}