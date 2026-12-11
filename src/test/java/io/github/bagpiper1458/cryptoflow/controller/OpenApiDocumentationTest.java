package io.github.bagpiper1458.cryptoflow.controller;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import org.junit.jupiter.api.BeforeEach;

import static org.mockito.Mockito.when;

import java.util.Map;
/**
 * Verifies the generated OpenAPI specification and ensures
 * that documented examples are compatible with the actual APIs.
 */
@SpringBootTest
@AutoConfigureMockMvc
class OpenApiDocumentationTest {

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

    private static final String DOCS_URL =
        "/v3/api-docs";

    private static final String ENCRYPT_URL =
        "/api/v1/crypto/encrypt";

    private static final String DECRYPT_URL =
        "/api/v1/crypto/decrypt";

    private static final String SCHEMAS =
        "$.components.schemas.";

    private static final String ENCRYPT_SCHEMA =
        SCHEMAS + "EncryptRequest";

    private static final String DECRYPT_SCHEMA =
        SCHEMAS + "DecryptRequest";

    private static final String ERROR_SCHEMA_REF =
        "#/components/schemas/ApiErrorResponse";

    @Autowired
    private MockMvc mockMvc;

    private DocumentContext getOpenApi() throws Exception {

        MvcResult result = mockMvc.perform(
                get(DOCS_URL)
                    .accept(MediaType.APPLICATION_JSON)
            )
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(
                MediaType.APPLICATION_JSON
            ))
            .andReturn();

        return JsonPath.parse(
            result.getResponse().getContentAsString(
                StandardCharsets.UTF_8
            )
        );
    }

    private static String getExample(
        DocumentContext docs,
        String schema,
        String field
    ) {
        return docs.read(
            SCHEMAS + schema + ".properties."
                + field + ".example",
            String.class
        );
    }

    @Test
    void shouldExposeOpenApiMetadata() throws Exception {

        DocumentContext docs = getOpenApi();

        assertTrue(
            docs.read("openapi", String.class)
                .startsWith("3.1.")
        );

        assertEquals(
            "CryptoFlow REST API",
            docs.read("$.info.title", String.class)
        );

        assertEquals(
            "v1",
            docs.read("$.info.version", String.class)
        );

        assertEquals(
            "https://github.com/bagpiper1458/cryptoflow",
            docs.read("$.externalDocs.url", String.class)
        );
    }

    @Test
    void shouldDocumentAllRestOperations()
        throws Exception {

        DocumentContext docs = getOpenApi();

        assertEquals(
            "Get application status",
            docs.read(
                "$.paths['/api/v1/status'].get.summary",
                String.class
            )
        );

        assertEquals(
            "Encrypt plaintext",
            docs.read(
                "$.paths['/api/v1/crypto/encrypt'].post.summary",
                String.class
            )
        );

        assertEquals(
            "Decrypt authenticated payload",
            docs.read(
                "$.paths['/api/v1/crypto/decrypt'].post.summary",
                String.class
            )
        );

        assertEquals(
            "Register a new user",
            docs.read(
                "$.paths['/api/v1/auth/register'].post.summary",
                String.class
            )
        );

        assertEquals(
            "Log in and obtain an access token",
            docs.read(
                "$.paths['/api/v1/auth/login'].post.summary",
                String.class
            )
        );

        assertEquals(
            "Get current user profile",
            docs.read(
                "$.paths['/api/v1/users/me'].get.summary",
                String.class
            )
        );

        assertEquals(
            "Get personal operation history",
            docs.read(
                "$.paths['/api/v1/crypto/operations'].get.summary",
                String.class
            )
        );

        assertEquals(
            "Get personal operation statistics",
            docs.read(
                "$.paths['/api/v1/crypto/statistics'].get.summary",
                String.class
            )
        );

        List<String> tags = docs.read("$.tags[*].name");

        assertEquals(
            Set.of(
                "Application Status",
                "Cryptographic Operations",
                "Authentication",
                "User Dashboard"
            ),
            Set.copyOf(tags)
        );
    }

    @Test
    void shouldDocumentCryptographicResponseSchemas()
        throws Exception {

        DocumentContext docs = getOpenApi();

        for (String operation : List.of("encrypt", "decrypt")) {

            String responsePath =
                "$.paths['/api/v1/crypto/"
                    + operation + "'].post.responses";

            String successSchema =
                operation.equals("encrypt")
                    ? "EncryptResponse"
                    : "DecryptResponse";

            assertEquals(
                "#/components/schemas/" + successSchema,
                docs.read(
                    responsePath
                        + "['200'].content['application/json']"
                        + ".schema['$ref']",
                    String.class
                )
            );

            for (String code : List.of("400", "401", "403", "500")) {

                assertEquals(
                    ERROR_SCHEMA_REF,
                    docs.read(
                        responsePath
                            + "['" + code + "']"
                            + ".content['application/json']"
                            + ".schema['$ref']",
                        String.class
                    )
                );
            }
        }
    }

    @Test
    void shouldDocumentRequestValidationConstraints()
        throws Exception {

        DocumentContext docs = getOpenApi();

        List<String> encryptRequired =
            docs.read(ENCRYPT_SCHEMA + ".required");

        List<String> decryptRequired =
            docs.read(DECRYPT_SCHEMA + ".required");

        assertEquals(
            Set.of(
                "keyBase64",
                "plaintextBase64",
                "aadBase64"
            ),
            Set.copyOf(encryptRequired)
        );

        assertEquals(
            Set.of(
                "keyBase64",
                "payloadBase64",
                "aadBase64"
            ),
            Set.copyOf(decryptRequired)
        );

        assertEquals(
            Integer.valueOf(24),
            docs.read(
                ENCRYPT_SCHEMA
                    + ".properties.keyBase64.maxLength",
                Integer.class
            )
        );

        assertEquals(
            Integer.valueOf(87384),
            docs.read(
                ENCRYPT_SCHEMA
                    + ".properties.plaintextBase64.maxLength",
                Integer.class
            )
        );

        assertEquals(
            Integer.valueOf(5464),
            docs.read(
                ENCRYPT_SCHEMA
                    + ".properties.aadBase64.maxLength",
                Integer.class
            )
        );

        assertEquals(
            Integer.valueOf(24),
            docs.read(
                DECRYPT_SCHEMA
                    + ".properties.keyBase64.maxLength",
                Integer.class
            )
        );

        assertEquals(
            Integer.valueOf(87420),
            docs.read(
                DECRYPT_SCHEMA
                    + ".properties.payloadBase64.maxLength",
                Integer.class
            )
        );

        assertEquals(
            Integer.valueOf(5464),
            docs.read(
                DECRYPT_SCHEMA
                    + ".properties.aadBase64.maxLength",
                Integer.class
            )
        );
    }

    @Test
    void shouldDocumentBase64ContentEncoding()
        throws Exception {

        DocumentContext docs = getOpenApi();

        List<String> fields = List.of(
            "EncryptRequest.properties.keyBase64",
            "EncryptRequest.properties.plaintextBase64",
            "EncryptRequest.properties.aadBase64",
            "EncryptResponse.properties.payloadBase64",
            "DecryptRequest.properties.keyBase64",
            "DecryptRequest.properties.payloadBase64",
            "DecryptRequest.properties.aadBase64",
            "DecryptResponse.properties.plaintextBase64"
        );

        for (String field : fields) {

            assertEquals(
                "base64",
                docs.read(
                    SCHEMAS + field + ".contentEncoding",
                    String.class
                ),
                field
            );
        }
    }

    @Test
    void shouldDocumentErrorCodesAndStatusExamples()
        throws Exception {

        DocumentContext docs = getOpenApi();

        List<String> errorCodes = docs.read(
            SCHEMAS + "ApiErrorResponse.properties.code.enum"
        );

        assertEquals(
            Set.of(
                "INVALID_CRYPTO_INPUT",
                "VALIDATION_FAILED",
                "MALFORMED_REQUEST",
                "DECRYPTION_FAILED",
                "CRYPTO_OPERATION_FAILED",
                "USERNAME_ALREADY_EXISTS",
                "INVALID_CREDENTIALS",
                "AUTH_OPERATION_FAILED",
                "UNAUTHORIZED",
                "FORBIDDEN",
                "INVALID_AUTHENTICATION_REQUEST"
            ),
            Set.copyOf(errorCodes)
        );

        assertEquals(
            "CryptoFlow",
            getExample(docs, "StatusResponse", "application")
        );

        assertEquals(
            "UP",
            getExample(docs, "StatusResponse", "status")
        );
    }

    @Test
    void shouldExecuteDocumentedDecryptionExample()
        throws Exception {

        DocumentContext docs = getOpenApi();

        String key = getExample(
            docs, "DecryptRequest", "keyBase64"
        );

        String payload = getExample(
            docs, "DecryptRequest", "payloadBase64"
        );

        String aad = getExample(
            docs, "DecryptRequest", "aadBase64"
        );

        String expectedPlaintext = getExample(
            docs, "DecryptResponse", "plaintextBase64"
        );

        String request = """
            {
                "keyBase64": "%s",
                "payloadBase64": "%s",
                "aadBase64": "%s"
            }
            """.formatted(key, payload, aad);

        mockMvc.perform(
                post(DECRYPT_URL)
                    .header("Authorization", authorizationHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.plaintextBase64")
                .value(expectedPlaintext));
    }

    @Test
    void shouldExecuteDocumentedEncryptionExample()
        throws Exception {

        DocumentContext docs = getOpenApi();

        String key = getExample(
            docs, "EncryptRequest", "keyBase64"
        );

        String plaintext = getExample(
            docs, "EncryptRequest", "plaintextBase64"
        );

        String aad = getExample(
            docs, "EncryptRequest", "aadBase64"
        );

        String encryptRequest = """
            {
                "keyBase64": "%s",
                "plaintextBase64": "%s",
                "aadBase64": "%s"
            }
            """.formatted(key, plaintext, aad);

        MvcResult result = mockMvc.perform(
                post(ENCRYPT_URL)
                    .header("Authorization", authorizationHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(encryptRequest)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.payloadBase64").isString())
            .andReturn();

        String payload = JsonPath.read(
            result.getResponse().getContentAsString(
                StandardCharsets.UTF_8
            ),
            "$.payloadBase64"
        );

        String decryptRequest = """
            {
                "keyBase64": "%s",
                "payloadBase64": "%s",
                "aadBase64": "%s"
            }
            """.formatted(key, payload, aad);

        mockMvc.perform(
                post(DECRYPT_URL)
                    .header("Authorization", authorizationHeader())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(decryptRequest)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.plaintextBase64")
                .value(plaintext));
    }

    @Test
    void shouldDocumentBearerSecurityScheme()
            throws Exception {

        DocumentContext docs = getOpenApi();

        String schemePath =
            "$.components.securitySchemes.bearerAuth";

        assertEquals(
            "http",
            docs.read(
                schemePath + ".type",
                String.class
            )
        );

        assertEquals(
            "bearer",
            docs.read(
                schemePath + ".scheme",
                String.class
            )
        );

        assertEquals(
            "JWT",
            docs.read(
                schemePath + ".bearerFormat",
                String.class
            )
        );
    }

    @Test
    void shouldRequireBearerAuthenticationForProtectedOperations()
            throws Exception {

        DocumentContext docs = getOpenApi();

        List<String> protectedOperations = List.of(
            "$.paths['/api/v1/crypto/encrypt'].post",
            "$.paths['/api/v1/crypto/decrypt'].post",
            "$.paths['/api/v1/users/me'].get",
            "$.paths['/api/v1/crypto/operations'].get",
            "$.paths['/api/v1/crypto/statistics'].get"
        );

        for (String operation : protectedOperations) {

            List<Map<String, List<String>>> security =
                docs.read(operation + ".security");

            assertEquals(
                List.of(
                    Map.of("bearerAuth", List.of())
                ),
                security,
                operation
            );
        }
    }

    @Test
    void shouldNotRequireAuthenticationForPublicOperations()
            throws Exception {

        DocumentContext docs = getOpenApi();

        Map<String, Object> root = docs.read("$");

        Object globalSecurity = root.get("security");

        assertTrue(
            globalSecurity == null ||
            List.of().equals(globalSecurity),
            "Global authentication must not be required"
        );

        List<String> publicOperations = List.of(
            "$.paths['/api/v1/status'].get",
            "$.paths['/api/v1/auth/register'].post",
            "$.paths['/api/v1/auth/login'].post"
        );

        for (String operation : publicOperations) {

            Map<String, Object> definition =
                docs.read(operation);

            Object security = definition.get("security");

            assertTrue(
                security == null ||
                List.of().equals(security),
                operation
            );
        }
    }

    @Test
    void shouldDocumentSecurityErrorResponses()
            throws Exception {

        DocumentContext docs = getOpenApi();

        List<String> protectedOperations = List.of(
            "$.paths['/api/v1/crypto/encrypt'].post",
            "$.paths['/api/v1/crypto/decrypt'].post",
            "$.paths['/api/v1/users/me'].get",
            "$.paths['/api/v1/crypto/operations'].get",
            "$.paths['/api/v1/crypto/statistics'].get"
        );

        for (String operation : protectedOperations) {

            for (String code : List.of("401", "403")) {

                String responsePath =
                    operation + ".responses['" + code + "']";

                assertEquals(
                    ERROR_SCHEMA_REF,
                    docs.read(
                        responsePath
                            + ".content['application/json']"
                            + ".schema['$ref']",
                        String.class
                    ),
                    operation + " HTTP " + code
                );

                assertEquals(
                    "no-store",
                    docs.read(
                        responsePath
                            + ".headers['Cache-Control']"
                            + ".schema.example",
                        String.class
                    )
                );

                assertEquals(
                    "string",
                    docs.read(
                        responsePath
                            + ".headers['WWW-Authenticate']"
                            + ".schema.type",
                        String.class
                    )
                );

                String description = docs.read(
                    responsePath + ".description",
                    String.class
                );

                assertTrue(
                    description.contains(
                        code.equals("401")
                            ? "UNAUTHORIZED"
                            : "FORBIDDEN"
                    )
                );
            }
        }
    }

}