package io.github.bagpiper1458.cryptoflow.controller;

import java.security.GeneralSecurityException;
import java.util.Base64;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.service.CryptoService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.AdditionalMatchers.aryEq;
import static org.mockito.Mockito.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Tests the cryptographic controller in isolation
 * using a mocked service dependency.
 */
@WebMvcTest(CryptoController.class)
@AutoConfigureMockMvc(addFilters = false)
class CryptoControllerMockTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private CryptoService cryptoService;

    @MockitoBean
    private UserRepository userRepository;

    private static String encode(byte[] value) {
        return Base64.getEncoder().encodeToString(value);
    }

    @Test
    void shouldDecodeInputAndDelegateEncryption()
        throws Exception {

        byte[] key = new byte[16];
        byte[] plaintext = new byte[]{1, 2, 3};
        byte[] aad = new byte[]{4, 5};

        // Simulated service result, not a real AES-GCM payload.
        byte[] payload = new byte[31];

        when(cryptoService.encrypt(
            eq(1L),
            any(byte[].class),
            any(byte[].class),
            any(byte[].class)
        )).thenReturn(payload);

        String request = """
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

        mockMvc.perform(
                post("/api/v1/crypto/encrypt")
                    .principal(() -> "1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request)
            )
            .andExpect(status().isOk())
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.payloadBase64").value(
                encode(payload)
            ));

        verify(cryptoService).encrypt(
            eq(1L),
            aryEq(key),
            aryEq(plaintext),
            aryEq(aad)
        );

        verifyNoMoreInteractions(cryptoService);
    }

    @Test
    void shouldDecodeInputAndDelegateDecryption()
        throws Exception {

        byte[] key = new byte[16];
        byte[] payload = new byte[31];
        byte[] aad = new byte[]{4, 5};

        byte[] plaintext = new byte[]{1, 2, 3};

        when(cryptoService.decrypt(
            eq(1L),
            any(byte[].class),
            any(byte[].class),
            any(byte[].class)
        )).thenReturn(plaintext);

        String request = """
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

        mockMvc.perform(
                post("/api/v1/crypto/decrypt")
                    .principal(() -> "1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request)
            )
            .andExpect(status().isOk())
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.plaintextBase64").value(
                encode(plaintext)
            ));

        verify(cryptoService).decrypt(
            eq(1L),
            aryEq(key),
            aryEq(payload),
            aryEq(aad)
        );

        verifyNoMoreInteractions(cryptoService);
    }

    @Test
    void shouldReturnGenericInternalServerError()
        throws Exception {

        when(cryptoService.encrypt(
            eq(1L),
            any(byte[].class),
            any(byte[].class),
            any(byte[].class)
        )).thenThrow(
            new GeneralSecurityException(
                "Simulated internal cryptographic failure"
            )
        );

        String request = """
            {
                "keyBase64": "%s",
                "plaintextBase64": "AQID",
                "aadBase64": ""
            }
            """.formatted(encode(new byte[16]));

        mockMvc.perform(
                post("/api/v1/crypto/encrypt")
                    .principal(() -> "1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request)
            )
            .andExpect(status().isInternalServerError())
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.code").value(
                "CRYPTO_OPERATION_FAILED"
            ))
            .andExpect(jsonPath("$.message").value(
                "Unable to complete the cryptographic operation."
            ))
            .andExpect(jsonPath("$.trace").doesNotExist())
            .andExpect(jsonPath("$.payloadBase64").doesNotExist());

        verify(cryptoService).encrypt(
            eq(1L),
            aryEq(new byte[16]),
            aryEq(new byte[]{1, 2, 3}),
            aryEq(new byte[0])
        );
    }

    @Test
    void shouldNotInvokeServiceForInvalidInput()
        throws Exception {

        String request = """
            {
                "keyBase64": "%%%",
                "plaintextBase64": "",
                "aadBase64": ""
            }
            """;

        mockMvc.perform(
                post("/api/v1/crypto/encrypt")
                    .principal(() -> "1")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value(
                "INVALID_CRYPTO_INPUT"
            ));

        verifyNoInteractions(cryptoService);
    }
}