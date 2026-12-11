package io.github.bagpiper1458.cryptoflow.controller;

import java.util.Base64;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import io.github.bagpiper1458.cryptoflow.service.CryptoService;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

import org.springframework.test.context.bean.override.mockito.MockitoBean;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import org.junit.jupiter.api.BeforeEach;

import static org.mockito.Mockito.when;

/**
 * Integration tests for cryptographic API error responses.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CryptoErrorHandlingTest {

    @BeforeEach
    void setUpAuthenticatedUser() {
        when(userRepository.existsById(1L))
            .thenReturn(true);
    }

    @Autowired
    private JwtTokenService jwtTokenService;

    private String authorizationHeader() {
        return "Bearer " +
            jwtTokenService.generateAccessToken(1L);
    }

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private CryptoOperationRepository repository;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CryptoService cryptoService;

    @Test
    void shouldReturnInvalidCryptoInputError() throws Exception {

        String request = """
            {
                "keyBase64": "%%%",
                "plaintextBase64": "",
                "aadBase64": ""
            }
            """;

        mockMvc.perform(
                post("/api/v1/crypto/encrypt")
                    .header("Authorization", authorizationHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request)
            )
            .andExpect(status().isBadRequest())
            .andExpect(content().contentTypeCompatibleWith(
                MediaType.APPLICATION_JSON
            ))
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.code").value(
                "INVALID_CRYPTO_INPUT"
            ))
            .andExpect(jsonPath("$.message").value(
                "Invalid cryptographic input."
            ));
    }

    @Test
    void shouldReturnValidationFailure() throws Exception {

        String request = """
            {
                "plaintextBase64": "",
                "aadBase64": ""
            }
            """;

        mockMvc.perform(
                post("/api/v1/crypto/encrypt")
                    .header("Authorization", authorizationHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "VALIDATION_FAILED"
            ))
            .andExpect(jsonPath("$.message").value(
                "Request validation failed."
            ));
    }

    @Test
    void shouldReturnMalformedRequestError() throws Exception {

        mockMvc.perform(
                post("/api/v1/crypto/encrypt")
                    .header("Authorization", authorizationHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{")
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "MALFORMED_REQUEST"
            ))
            .andExpect(jsonPath("$.message").value(
                "Invalid or unreadable request body."
            ));
    }

    @Test
    void shouldReturnDecryptionAuthenticationError()
        throws Exception {

        byte[] key = new byte[16];
        byte[] plaintext = new byte[]{1, 2, 3};
        byte[] aad = new byte[0];

        byte[] payload = cryptoService.encrypt(
            1L, key, plaintext, aad
        );

        String keyBase64 = Base64.getEncoder()
            .encodeToString(key);

        String payloadBase64 = Base64.getEncoder()
            .encodeToString(payload);

        String request = """
            {
                "keyBase64": "%s",
                "payloadBase64": "%s",
                "aadBase64": "AQ=="
            }
            """.formatted(keyBase64, payloadBase64);

        mockMvc.perform(
                post("/api/v1/crypto/decrypt")
                    .header("Authorization", authorizationHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "DECRYPTION_FAILED"
            ))
            .andExpect(jsonPath("$.message").value(
                "Decryption authentication failed."
            ))
            .andExpect(jsonPath("$.plaintextBase64").doesNotExist());
    }
}