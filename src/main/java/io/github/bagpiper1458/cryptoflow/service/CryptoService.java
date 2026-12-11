package io.github.bagpiper1458.cryptoflow.service;

import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;

import org.springframework.stereotype.Service;

import java.security.GeneralSecurityException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Objects;

@Service
public class CryptoService {

    private final AesGcmCipher aesGcmCipher;
    private final CryptoOperationRepository repository;

    public CryptoService(
            AesGcmCipher aesGcmCipher,
            CryptoOperationRepository repository) {

        this.aesGcmCipher = Objects.requireNonNull(aesGcmCipher);
        this.repository = Objects.requireNonNull(repository);
    }

    public byte[] encrypt(
            byte[] key,
            byte[] plaintext,
            byte[] aad) throws GeneralSecurityException {

        byte[] payload = aesGcmCipher.encrypt(
            key, plaintext, aad
        );

        recordOperation(OperationType.ENCRYPT);

        return payload;
    }

    public byte[] decrypt(
            byte[] key,
            byte[] payload,
            byte[] aad) throws GeneralSecurityException {

        byte[] plaintext = aesGcmCipher.decrypt(
            key, payload, aad
        );

        recordOperation(OperationType.DECRYPT);

        return plaintext;
    }

    private void recordOperation(OperationType operationType) {
        CryptoOperation operation = new CryptoOperation(
            operationType,
            LocalDateTime.now(ZoneOffset.UTC)
        );

        repository.save(operation);
    }
}