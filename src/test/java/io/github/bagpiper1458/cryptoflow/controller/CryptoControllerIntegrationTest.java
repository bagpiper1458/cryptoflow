package io.github.bagpiper1458.cryptoflow.controller;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Random;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import org.springframework.dao.DataAccessResourceFailureException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import org.junit.jupiter.api.BeforeEach;

import static org.mockito.Mockito.when;
/**
 * Integration tests for the complete cryptographic API workflow.
 */
@SpringBootTest
@AutoConfigureMockMvc
class CryptoControllerIntegrationTest {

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

    private static final String ENCRYPT_URL =
        "/api/v1/crypto/encrypt";

    private static final String DECRYPT_URL =
        "/api/v1/crypto/decrypt";

    // Test-only key.
    private static final byte[] KEY = new byte[16];

    @Autowired
    private MockMvc mockMvc;

    private static String encode(byte[] value) {
        return Base64.getEncoder().encodeToString(value);
    }

    private static byte[] decode(String value) {
        return Base64.getDecoder().decode(value);
    }

    private static String encryptRequest(
        byte[] key,
        byte[] plaintext,
        byte[] aad
    ) {
        return """
            {
                "keyBase64": "%s",
                "plaintextBase64": "%s",
                "aadBase64": "%s"
            }
            """.formatted(
                encode(key),
                encode(plaintext),
                encode(aad)
            );
    }

    private static String decryptRequest(
        byte[] key,
        byte[] payload,
        byte[] aad
    ) {
        return """
            {
                "keyBase64": "%s",
                "payloadBase64": "%s",
                "aadBase64": "%s"
            }
            """.formatted(
                encode(key),
                encode(payload),
                encode(aad)
            );
    }

    private ResultActions performEncrypt(
        byte[] key,
        byte[] plaintext,
        byte[] aad
    ) throws Exception {

        return mockMvc.perform(
            post(ENCRYPT_URL)
                .header("Authorization", authorizationHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(encryptRequest(key, plaintext, aad))
        );
    }

    private ResultActions performDecrypt(
        byte[] key,
        byte[] payload,
        byte[] aad
    ) throws Exception {

        return mockMvc.perform(
            post(DECRYPT_URL)
                .header("Authorization", authorizationHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .content(decryptRequest(key, payload, aad))
        );
    }

    private byte[] encrypt(
        byte[] key,
        byte[] plaintext,
        byte[] aad
    ) throws Exception {

        MvcResult result = performEncrypt(key, plaintext, aad)
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(
                MediaType.APPLICATION_JSON
            ))
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.payloadBase64").isString())
            .andReturn();

        String payloadBase64 = JsonPath.read(
            result.getResponse().getContentAsString(
                StandardCharsets.UTF_8
            ),
            "$.payloadBase64"
        );

        return decode(payloadBase64);
    }

    private byte[] decrypt(
        byte[] key,
        byte[] payload,
        byte[] aad
    ) throws Exception {

        MvcResult result = performDecrypt(key, payload, aad)
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(
                MediaType.APPLICATION_JSON
            ))
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.plaintextBase64").isString())
            .andReturn();

        String plaintextBase64 = JsonPath.read(
            result.getResponse().getContentAsString(
                StandardCharsets.UTF_8
            ),
            "$.plaintextBase64"
        );

        return decode(plaintextBase64);
    }

    @Test
    void shouldEncryptAndDecryptText() throws Exception {

        byte[] plaintext = "Hello, CryptoFlow!"
            .getBytes(StandardCharsets.UTF_8);

        byte[] aad = "cryptoflow-test"
            .getBytes(StandardCharsets.UTF_8);

        byte[] payload = encrypt(KEY, plaintext, aad);

        assertEquals(plaintext.length + 28, payload.length);

        assertArrayEquals(
            plaintext,
            decrypt(KEY, payload, aad)
        );
    }

    @Test
    void shouldSupportArbitraryBinaryData() throws Exception {

        byte[] plaintext = new byte[256];

        for (int i = 0; i < plaintext.length; i++) {
            plaintext[i] = (byte) i;
        }

        byte[] aad = new byte[]{0, 1, (byte) 255};

        byte[] payload = encrypt(KEY, plaintext, aad);

        assertArrayEquals(
            plaintext,
            decrypt(KEY, payload, aad)
        );
    }

    @Test
    void shouldSupportEmptyPlaintextAndAad() throws Exception {

        byte[] plaintext = new byte[0];
        byte[] aad = new byte[0];

        byte[] payload = encrypt(KEY, plaintext, aad);

        assertEquals(28, payload.length);

        assertArrayEquals(
            plaintext,
            decrypt(KEY, payload, aad)
        );
    }

    @Test
    void shouldSupportMaximumInputSizes() throws Exception {

        byte[] plaintext = new byte[65536];
        byte[] aad = new byte[4096];

        // Deterministic test data, not cryptographic randomness.
        Random random = new Random(42);

        random.nextBytes(plaintext);
        random.nextBytes(aad);

        byte[] payload = encrypt(KEY, plaintext, aad);

        assertEquals(65564, payload.length);

        assertArrayEquals(
            plaintext,
            decrypt(KEY, payload, aad)
        );
    }

    @Test
    void shouldGenerateDifferentNonces() throws Exception {

        byte[] plaintext = new byte[]{1, 2, 3};
        byte[] aad = new byte[0];

        byte[] first = encrypt(KEY, plaintext, aad);
        byte[] second = encrypt(KEY, plaintext, aad);

        byte[] firstNonce = Arrays.copyOfRange(first, 0, 12);
        byte[] secondNonce = Arrays.copyOfRange(second, 0, 12);

        assertFalse(Arrays.equals(firstNonce, secondNonce));

        assertArrayEquals(
            plaintext,
            decrypt(KEY, first, aad)
        );

        assertArrayEquals(
            plaintext,
            decrypt(KEY, second, aad)
        );
    }

    @Test
    void shouldRejectIncorrectKey() throws Exception {

        byte[] plaintext = new byte[]{1, 2, 3};
        byte[] aad = new byte[0];

        byte[] payload = encrypt(KEY, plaintext, aad);

        byte[] incorrectKey = KEY.clone();
        incorrectKey[0] ^= 0x01;

        performDecrypt(incorrectKey, payload, aad)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "DECRYPTION_FAILED"
            ))
            .andExpect(jsonPath("$.plaintextBase64").doesNotExist());
    }

    @Test
    void shouldRejectTamperedPayload() throws Exception {

        byte[] plaintext = new byte[]{1, 2, 3};
        byte[] aad = new byte[0];

        byte[] payload = encrypt(KEY, plaintext, aad);

        payload[payload.length - 1] ^= 0x01;

        performDecrypt(KEY, payload, aad)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "DECRYPTION_FAILED"
            ))
            .andExpect(jsonPath("$.plaintextBase64").doesNotExist());
    }

    @Test
    void shouldRejectOversizedDecodedPlaintext() throws Exception {

        byte[] plaintext = new byte[65537];

        performEncrypt(KEY, plaintext, new byte[0])
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "INVALID_CRYPTO_INPUT"
            ));
    }

    @Test
    void shouldRejectOversizedEncodedAad() throws Exception {

        byte[] aad = new byte[4099];

        performEncrypt(KEY, new byte[0], aad)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "VALIDATION_FAILED"
            ));
    }

    @Test
    void shouldRejectTruncatedPayload() throws Exception {

        byte[] payload = new byte[27];

        performDecrypt(KEY, payload, new byte[0])
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "INVALID_CRYPTO_INPUT"
            ));
    }

    @Test
    void shouldRejectUnsupportedContentType() throws Exception {

        mockMvc.perform(
                post(ENCRYPT_URL)
                    .header("Authorization", authorizationHeader())
                    .contentType(MediaType.TEXT_PLAIN)
                    .content("invalid request")
            )
            .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void shouldRejectUnsupportedHttpMethod() throws Exception {

        mockMvc.perform(
                get(ENCRYPT_URL)
                    .header("Authorization", authorizationHeader())
            )
            .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void shouldReturnInternalServerErrorWhenPersistenceFails()
            throws Exception {

        when(repository.save(any(CryptoOperation.class)))
            .thenThrow(new DataAccessResourceFailureException(
                "Simulated database failure"
            ));

        mockMvc.perform(
            post(ENCRYPT_URL)
                .header("Authorization", authorizationHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "keyBase64": "AAECAwQFBgcICQoLDA0ODw==",
                        "plaintextBase64": "SGVsbG8=",
                        "aadBase64": ""
                    }
                    """)
        )
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code")
                .value("CRYPTO_OPERATION_FAILED"))
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ));
    }
}