package io.github.bagpiper1458.cryptoflow.security;

import io.github.bagpiper1458.cryptoflow.config.JwtConfiguration;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;

import static org.mockito.Mockito.when;
/**
 * Integration tests for JWT authentication and
 * HTTP endpoint authorization.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityIntegrationTest {

    @BeforeEach
    void setUpAuthenticatedUser() {
        when(userRepository.existsById(1L))
            .thenReturn(true);
    }

    private static final String KEY =
        "AAECAwQFBgcICQoLDA0ODw==";

    private static final String PLAINTEXT =
        "SGVsbG8sIENyeXB0b0Zsb3ch";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @MockitoBean
    private CryptoOperationRepository repository;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void shouldAllowPublicStatusEndpoint()
            throws Exception {

        mockMvc.perform(get("/api/v1/status"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void shouldRejectUnauthenticatedEncryption()
            throws Exception {

        mockMvc.perform(
            post("/api/v1/crypto/encrypt")
                .contentType(MediaType.APPLICATION_JSON)
                .content(encryptBody())
        )
            .andExpect(status().isUnauthorized())
            .andExpect(header().exists("WWW-Authenticate"));

        verifyNoInteractions(repository);
    }

    @Test
    void shouldRejectUnauthenticatedDecryption()
            throws Exception {

        mockMvc.perform(
            post("/api/v1/crypto/decrypt")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "keyBase64": "%s",
                        "payloadBase64": "",
                        "aadBase64": ""
                    }
                    """.formatted(KEY))
        )
            .andExpect(status().isUnauthorized());

        verifyNoInteractions(repository);
    }

    @Test
    void shouldAllowAuthenticatedEncryptionAndDecryption()
            throws Exception {

        String token =
            jwtTokenService.generateAccessToken(1L);

        String response = encryptWithToken(token)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.payloadBase64").isString())
            .andReturn()
            .getResponse()
            .getContentAsString();

        String payload = JsonPath.read(
            response, "$.payloadBase64"
        );

        mockMvc.perform(
            post("/api/v1/crypto/decrypt")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "keyBase64": "%s",
                        "payloadBase64": "%s",
                        "aadBase64": ""
                    }
                    """.formatted(KEY, payload))
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.plaintextBase64")
                .value(PLAINTEXT));

        verify(repository, times(2))
            .save(any(CryptoOperation.class));

        // A previous authenticated request must not
        // authenticate a subsequent request automatically.
        mockMvc.perform(
            post("/api/v1/crypto/encrypt")
                .contentType(MediaType.APPLICATION_JSON)
                .content(encryptBody())
        )
            .andExpect(status().isUnauthorized());

        verifyNoMoreInteractions(repository);
    }

    @Test
    void shouldRejectMalformedToken()
            throws Exception {

        assertTokenRejected("invalid-token");
    }

    @Test
    void shouldRejectTamperedToken()
            throws Exception {

        String token =
            jwtTokenService.generateAccessToken(1L);

        String[] parts = token.split("\\.");

        assertEquals(3, parts.length);

        String signature = parts[2];

        char replacement =
            signature.charAt(0) == 'A' ? 'B' : 'A';

        String tamperedToken =
            parts[0] + "." +
            parts[1] + "." +
            replacement + signature.substring(1);

        assertTokenRejected(tamperedToken);
    }

    @Test
    void shouldRejectExpiredToken()
            throws Exception {

        String token = signedToken(
            JwtConfiguration.ISSUER,
            JwtConfiguration.AUDIENCE,
            "1",
            Instant.now().minusSeconds(120)
        );

        assertTokenRejected(token);
    }

    @Test
    void shouldRejectIncorrectIssuer()
            throws Exception {

        String token = signedToken(
            "untrusted-issuer",
            JwtConfiguration.AUDIENCE,
            "1",
            Instant.now().plusSeconds(900)
        );

        assertTokenRejected(token);
    }

    @Test
    void shouldRejectIncorrectAudience()
            throws Exception {

        String token = signedToken(
            JwtConfiguration.ISSUER,
            "other-api",
            "1",
            Instant.now().plusSeconds(900)
        );

        assertTokenRejected(token);
    }

    @Test
    void shouldRejectTokenWithoutExpiration()
            throws Exception {

        String token = signedToken(
            JwtConfiguration.ISSUER,
            JwtConfiguration.AUDIENCE,
            "1",
            null
        );

        assertTokenRejected(token);
    }

    @Test
    void shouldRejectInvalidSubject()
            throws Exception {

        String token = signedToken(
            JwtConfiguration.ISSUER,
            JwtConfiguration.AUDIENCE,
            "invalid-user-id",
            Instant.now().plusSeconds(900)
        );

        assertTokenRejected(token);
    }

    @Test
    void shouldDenyUnlistedEndpoint()
            throws Exception {

        String token =
            jwtTokenService.generateAccessToken(1L);

        mockMvc.perform(
            get("/api/v1/unlisted")
                .header("Authorization", "Bearer " + token)
        )
            .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectTokenForNonexistentUser()
            throws Exception {

        long nonexistentUserId = 999L;

        when(userRepository.existsById(nonexistentUserId))
            .thenReturn(false);

        String token = jwtTokenService
            .generateAccessToken(nonexistentUserId);

        encryptWithToken(token)
            .andExpect(status().isUnauthorized());

        verify(userRepository)
            .existsById(nonexistentUserId);

        verifyNoInteractions(repository);
    }

    @Test
    void shouldReturnJsonErrorForMissingToken()
            throws Exception {

        mockMvc.perform(
            post("/api/v1/crypto/encrypt")
                .contentType(MediaType.APPLICATION_JSON)
                .content(encryptBody())
        )
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(
                MediaType.APPLICATION_JSON
            ))
            .andExpect(header().string(
                "WWW-Authenticate", "Bearer"
            ))
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.code")
                .value("UNAUTHORIZED"))
            .andExpect(jsonPath("$.message")
                .value(
                    "Authentication is required or the access token is invalid."
                ))
            .andExpect(jsonPath("$.trace").doesNotExist())
            .andExpect(jsonPath("$.exception").doesNotExist());

        verifyNoInteractions(repository);
    }

    @Test
    void shouldReturnGenericJsonErrorForInvalidToken()
            throws Exception {

        for (String token : List.of(
                "invalid-token",
                "invalid token")) {

            encryptWithToken(token)
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(
                    MediaType.APPLICATION_JSON
                ))
                .andExpect(header().string(
                    "WWW-Authenticate",
                    "Bearer error=\"invalid_token\""
                ))
                .andExpect(header().string(
                    "Cache-Control", "no-store"
                ))
                .andExpect(jsonPath("$.code")
                    .value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message")
                    .value(
                        "Authentication is required or the access token is invalid."
                    ))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());
        }

        verifyNoInteractions(repository);
    }

    @Test
    void shouldReturnJsonErrorForForbiddenEndpoint()
            throws Exception {

        String token =
            jwtTokenService.generateAccessToken(1L);

        mockMvc.perform(
            get("/api/v1/unlisted")
                .header(
                    "Authorization",
                    "Bearer " + token
                )
        )
            .andExpect(status().isForbidden())
            .andExpect(content().contentTypeCompatibleWith(
                MediaType.APPLICATION_JSON
            ))
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.code")
                .value("FORBIDDEN"))
            .andExpect(jsonPath("$.message")
                .value("Access to this resource is denied."))
            .andExpect(jsonPath("$.trace").doesNotExist())
            .andExpect(jsonPath("$.exception").doesNotExist());

        verifyNoInteractions(repository);
    }

    private void assertTokenRejected(String token)
            throws Exception {

        encryptWithToken(token)
            .andExpect(status().isUnauthorized())
            .andExpect(content().contentTypeCompatibleWith(
                MediaType.APPLICATION_JSON
            ))
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(header().string(
                "WWW-Authenticate",
                "Bearer error=\"invalid_token\""
            ))
            .andExpect(jsonPath("$.code")
                .value("UNAUTHORIZED"))
            .andExpect(jsonPath("$.message")
                .value(
                    "Authentication is required or the access token is invalid."
                ));

        verifyNoInteractions(repository);
    }

    private ResultActions encryptWithToken(String token)
            throws Exception {

        return mockMvc.perform(
            post("/api/v1/crypto/encrypt")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(encryptBody())
        );
    }

    private String encryptBody() {
        return """
            {
                "keyBase64": "%s",
                "plaintextBase64": "%s",
                "aadBase64": ""
            }
            """.formatted(KEY, PLAINTEXT);
    }

    private String signedToken(
            String issuer,
            String audience,
            String subject,
            Instant expiresAt) {

        JwtClaimsSet.Builder claims =
            JwtClaimsSet.builder()
                .issuer(issuer)
                .audience(List.of(audience))
                .subject(subject)
                .issuedAt(
                    Instant.now().minusSeconds(600)
                )
                .id(UUID.randomUUID().toString());

        if (expiresAt != null) {
            claims.expiresAt(expiresAt);
        }

        JwsHeader header = JwsHeader
            .with(MacAlgorithm.HS256)
            .type("JWT")
            .build();

        return jwtEncoder.encode(
            JwtEncoderParameters.from(
                header,
                claims.build()
            )
        ).getTokenValue();
    }
}