package io.github.bagpiper1458.cryptoflow.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.ExternalDocumentation;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configures OpenAPI metadata for the CryptoFlow REST APIs.
 */
@Configuration
public class OpenApiConfiguration {

    @Bean
    public OpenAPI cryptoFlowOpenApi() {

        return new OpenAPI()
            .info(
                new Info()
                    .title("CryptoFlow REST API")
                    .version("v1")
                    .description("""
                        CryptoFlow is a full-stack cryptographic
                        engineering project.

                        This API provides AES-128-GCM authenticated
                        encryption and decryption using the Java
                        Cryptography Architecture (JCA). Authenticated
                        users can also submit bounded asynchronous
                        matrix verification jobs, list their own jobs,
                        poll individual results and cancel queued jobs.

                        All cryptographic inputs and outputs are
                        represented using Base64 encoding.

                        This application is currently intended for
                        local development and educational purposes.
                        Do not submit real cryptographic keys or
                        sensitive data.
                        """)
                    .contact(
                        new Contact()
                            .name("CryptoFlow Developer")
                            .url(
                                "https://github.com/bagpiper1458"
                            )
                    )
            )
            .externalDocs(
                new ExternalDocumentation()
                    .description("CryptoFlow GitHub Repository")
                    .url(
                        "https://github.com/bagpiper1458/cryptoflow"
                    )
            );
    }
}
