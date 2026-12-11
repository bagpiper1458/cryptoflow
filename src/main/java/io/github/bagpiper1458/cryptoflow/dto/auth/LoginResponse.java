package io.github.bagpiper1458.cryptoflow.dto.auth;

public record LoginResponse(
    String accessToken,
    String tokenType,
    long expiresIn
) {

    @Override
    public String toString() {
        return "LoginResponse[REDACTED]";
    }
}