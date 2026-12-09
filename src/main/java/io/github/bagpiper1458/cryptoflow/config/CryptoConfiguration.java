package io.github.bagpiper1458.cryptoflow.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;

/**
 * Configures cryptographic components for the application.
 */
@Configuration
public class CryptoConfiguration {

    /**
     * Registers the framework-independent AES-GCM implementation
     * as a Spring-managed bean.
     */
    @Bean
    public AesGcmCipher aesGcmCipher() {
        return new AesGcmCipher();
    }
}