package io.github.bagpiper1458.cryptoflow.dto.crypto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import io.github.bagpiper1458.cryptoflow.validation.CryptoApiLimits;

/**
 * Request for AES-128-GCM authenticated decryption.
 */
public record DecryptRequest(

    @NotNull
    @Size(max = CryptoApiLimits.MAX_KEY_BASE64_LENGTH)
    String keyBase64,

    @NotNull
    @Size(max = CryptoApiLimits.MAX_PAYLOAD_BASE64_LENGTH)
    String payloadBase64,

    @NotNull
    @Size(max = CryptoApiLimits.MAX_AAD_BASE64_LENGTH)
    String aadBase64

) {

    @Override
    public String toString() {
        return "DecryptRequest[REDACTED]";
    }
}