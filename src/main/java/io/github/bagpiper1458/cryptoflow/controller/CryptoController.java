package io.github.bagpiper1458.cryptoflow.controller;

import java.security.GeneralSecurityException;
import java.util.Base64;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptResponse;
import io.github.bagpiper1458.cryptoflow.service.CryptoService;
import io.github.bagpiper1458.cryptoflow.validation.CryptoInputDecoder;

/**
 * Provides REST endpoints for authenticated encryption
 * and decryption using AES-128-GCM.
 */
@RestController
@RequestMapping(
    value = "/api/v1/crypto",
    consumes = MediaType.APPLICATION_JSON_VALUE,
    produces = MediaType.APPLICATION_JSON_VALUE
)
public class CryptoController {

    private final CryptoService cryptoService;

    public CryptoController(CryptoService cryptoService) {
        this.cryptoService = cryptoService;
    }

    @PostMapping("/encrypt")
    public ResponseEntity<EncryptResponse> encrypt(
        @Valid @RequestBody EncryptRequest request
    ) throws GeneralSecurityException {

        byte[] key = CryptoInputDecoder.decodeKey(
            request.keyBase64()
        );

        byte[] plaintext = CryptoInputDecoder.decodePlaintext(
            request.plaintextBase64()
        );

        byte[] aad = CryptoInputDecoder.decodeAad(
            request.aadBase64()
        );

        byte[] payload = cryptoService.encrypt(
            key, plaintext, aad
        );

        String payloadBase64 = Base64.getEncoder()
            .encodeToString(payload);

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new EncryptResponse(payloadBase64));
    }

    @PostMapping("/decrypt")
    public ResponseEntity<DecryptResponse> decrypt(
        @Valid @RequestBody DecryptRequest request
    ) throws GeneralSecurityException {

        byte[] key = CryptoInputDecoder.decodeKey(
            request.keyBase64()
        );

        byte[] payload = CryptoInputDecoder.decodePayload(
            request.payloadBase64()
        );

        byte[] aad = CryptoInputDecoder.decodeAad(
            request.aadBase64()
        );

        byte[] plaintext = cryptoService.decrypt(
            key, payload, aad
        );

        String plaintextBase64 = Base64.getEncoder()
            .encodeToString(plaintext);

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new DecryptResponse(plaintextBase64));
    }
}