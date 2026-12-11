package io.github.bagpiper1458.cryptoflow.config;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;
import io.github.bagpiper1458.cryptoflow.service.CryptoService;

import static org.junit.jupiter.api.Assertions.*;

import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
/**
 * Verifies Spring bean registration and dependency injection
 * for cryptographic components.
 */
@SpringBootTest
class CryptoConfigurationTest {

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private CryptoOperationRepository repository;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private AesGcmCipher aesGcmCipher;

    @Autowired
    private CryptoService cryptoService;

    @Test
    void shouldRegisterSingletonCryptographicBeans() {
        assertSame(
            aesGcmCipher,
            applicationContext.getBean(AesGcmCipher.class)
        );

        assertSame(
            cryptoService,
            applicationContext.getBean(CryptoService.class)
        );
    }

    @Test
    void shouldProvideWorkingCryptographicService()
        throws Exception {

        byte[] key = new byte[16];

        byte[] plaintext =
            "Spring-managed cryptography"
                .getBytes(StandardCharsets.UTF_8);

        byte[] aad = new byte[0];

        byte[] payload = cryptoService.encrypt(
            1L, key, plaintext, aad
        );

        byte[] decrypted = aesGcmCipher.decrypt(
            key, payload, aad
        );

        assertArrayEquals(plaintext, decrypted);

        byte[] corePayload = aesGcmCipher.encrypt(
            key, plaintext, aad
        );

        assertArrayEquals(
            plaintext,
            cryptoService.decrypt(1L, key, corePayload, aad)
        );
    }

}