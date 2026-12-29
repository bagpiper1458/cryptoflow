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
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JobGlobalRateLimitFilter;
import io.github.bagpiper1458.cryptoflow.security.JobRequestFilter;
import io.github.bagpiper1458.cryptoflow.security.JsonRequestSizeFilter;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import org.junit.jupiter.api.BeforeEach;

import static org.mockito.Mockito.when;

import java.util.Map;
/**
 * Verifies the generated OpenAPI specification and ensures
 * that documented examples are compatible with the actual APIs.
 */
@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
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

        assertEquals(12, docs.read("$.paths", Map.class).size());
        assertEquals(12, docs.read("$.paths.*.*.operationId", List.class).size());
        assertEquals("Cancel a queued matrix verification job",
            docs.read("$.paths['/api/v1/jobs/{jobId}/cancel'].post.summary", String.class));
        assertEquals("List owned matrix verification jobs",
            docs.read("$.paths['/api/v1/jobs'].get.summary", String.class));
        assertEquals("Submit a matrix verification job",
            docs.read("$.paths['/api/v1/jobs/matrix'].post.summary", String.class));
        assertEquals("Get a matrix verification job",
            docs.read("$.paths['/api/v1/jobs/{jobId}'].get.summary", String.class));
        List<String> tags = docs.read("$.tags[*].name");

        assertEquals(
            Set.of(
                "Application Status",
                "Cryptographic Operations",
                "Authentication",
                "User Dashboard",
                "Asynchronous Jobs"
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
                "REQUEST_TOO_LARGE",
                "UNSUPPORTED_REQUEST_MEDIA_TYPE",
                "DECRYPTION_FAILED",
                "CRYPTO_OPERATION_FAILED",
                "USERNAME_ALREADY_EXISTS",
                "INVALID_CREDENTIALS",
                "AUTH_OPERATION_FAILED",
                "AUTH_SERVICE_UNAVAILABLE",
                "UNAUTHORIZED",
                "FORBIDDEN",
                "INVALID_AUTHENTICATION_REQUEST",
                "JOB_NOT_FOUND",
                "JOB_NOT_CANCELLABLE",
                "JOB_REQUEST_TOO_LARGE",
                "JOB_UNSUPPORTED_MEDIA_TYPE",
                "JOB_RATE_LIMIT_EXCEEDED",
                "JOB_ACTIVE_LIMIT_EXCEEDED",
                "JOB_RETAINED_LIMIT_EXCEEDED",
                "JOB_SERVICE_UNAVAILABLE",
                "JOB_OPERATION_FAILED"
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
    void shouldDocumentJobInputsAndStateDependentResponses() throws Exception {
        DocumentContext docs = getOpenApi();
        String submit = "$.paths['/api/v1/jobs/matrix'].post";
        String poll = "$.paths['/api/v1/jobs/{jobId}'].get";
        String json = ".content['application/json'].schema['$ref']";
        assertEquals(Boolean.TRUE, docs.read(submit + ".requestBody.required", Boolean.class));
        assertEquals("#/components/schemas/MatrixJobRequest", docs.read(submit + ".requestBody" + json));
        assertEquals("#/components/schemas/JobSubmissionResponse", docs.read(submit + ".responses['202']" + json));
        assertEquals("#/components/schemas/JobStatusResponse", docs.read(poll + ".responses['200']" + json));
        assertEquals("string", docs.read(submit + ".responses['202'].headers.Location.schema.type"));
        assertEquals("uuid", docs.read(poll + ".parameters[0].schema.format"));
        String input = SCHEMAS + "MatrixJobRequest";
        assertEquals(Boolean.FALSE, docs.read(input + ".additionalProperties", Boolean.class));
        assertEquals(Set.of("matrixType", "dimension", "vectorCount", "fixtureId"),
            Set.copyOf(docs.<List<String>>read(input + ".required")));
        String fields = input + ".properties.";
        assertEquals(Set.of("TOEPLITZ", "CIRCULANT"), Set.copyOf(docs.<List<String>>read(fields + "matrixType.enum")));
        assertEquals(Set.of("STANDARD_1", "IDENTITY"), Set.copyOf(docs.<List<String>>read(fields + "fixtureId.enum")));
        assertEquals("integer", docs.read(fields + "dimension.type"));
        assertEquals(Set.of(64, 128, 256, 512), Set.copyOf(docs.<List<Integer>>read(fields + "dimension.enum")));
        assertEquals(1, docs.read(fields + "vectorCount.minimum", Integer.class));
        assertEquals(256, docs.read(fields + "vectorCount.maximum", Integer.class));
        assertEquals(Set.of("jobId", "jobType"),
            docs.read(SCHEMAS + "JobSubmissionResponse.properties", Map.class).keySet());
        assertEquals(Set.of("QUEUED", "RUNNING", "SUCCEEDED", "FAILED", "CANCELLED"),
            Set.copyOf(docs.<List<String>>read(SCHEMAS + "JobStatusResponse.properties.status.enum")));
        assertEquals(Set.of("matrixType", "dimension", "vectorsVerified", "allMatched"),
            docs.read(SCHEMAS + "JobVerificationResult.properties", Map.class).keySet());
        assertEquals(Set.of("QUEUE_TIMEOUT", "EXECUTION_TIMEOUT", "EXECUTION_FAILED"),
            Set.copyOf(docs.<List<String>>read(SCHEMAS + "JobFailure.properties.code.enum")));
    }

    @Test
    void shouldDocumentOwnedJobPagesAndOptionalQueryConstraints() throws Exception {
        var docs = getOpenApi();
        String path = "$.paths['/api/v1/jobs'].get";
        assertEquals(Set.of("get"), docs.read("$.paths['/api/v1/jobs']", Map.class).keySet());
        assertFalse(docs.read(path, Map.class).containsKey("requestBody"));
        assertEquals("#/components/schemas/JobPageResponse",
            docs.read(path + ".responses['200'].content['application/json'].schema['$ref']"));
        String page = SCHEMAS + "JobPageResponse";
        var fields = Set.of("jobs", "page", "size", "totalElements", "totalPages", "hasNext", "activeCount");
        assertEquals(fields, docs.read(page + ".properties", Map.class).keySet());
        assertEquals(fields, Set.copyOf(docs.<List<String>>read(page + ".required")));
        assertEquals("#/components/schemas/JobStatusResponse", docs.read(page + ".properties.jobs.items['$ref']"));
        List<Map<String, Object>> parameters = docs.read(path + ".parameters");
        assertEquals(3, parameters.size());
        assertEquals(Set.of("page", "size", "status"),
            Set.copyOf(docs.<List<String>>read(path + ".parameters[*].name")));
        for (int i = 0; i < parameters.size(); i++) {
            var parameter = parameters.get(i);
            assertEquals("query", parameter.get("in"));
            assertNotEquals(Boolean.TRUE, parameter.get("required"));
            String schema = path + ".parameters[" + i + "].schema.";
            if ("status".equals(parameter.get("name"))) {
                assertEquals(Set.of("QUEUED", "RUNNING", "SUCCEEDED", "FAILED", "CANCELLED"),
                    Set.copyOf(docs.<List<String>>read(schema + "enum")));
            } else {
                boolean index = "page".equals(parameter.get("name"));
                assertEquals("integer", docs.read(schema + "type"));
                assertEquals(index ? 0 : 1, docs.read(schema + "minimum", Integer.class));
                assertEquals(index ? 31 : 32, docs.read(schema + "maximum", Integer.class));
                assertEquals(index ? 0 : 10, docs.read(schema + "default", Integer.class));
            }
        }
    }

    @Test
    void shouldDocumentQueuedCancellationWithoutMatrixSubmissionSemantics() throws Exception {
        var docs = getOpenApi();
        String path = "$.paths['/api/v1/jobs/{jobId}/cancel']";
        assertEquals(Set.of("post"), docs.read(path, Map.class).keySet());
        String operation = path + ".post";
        assertFalse(docs.read(operation, Map.class).containsKey("requestBody"));
        assertEquals(1, docs.read(operation + ".parameters", List.class).size());
        assertEquals("jobId", docs.read(operation + ".parameters[0].name"));
        assertEquals("uuid", docs.read(operation + ".parameters[0].schema.format"));
        String description = docs.read(operation + ".description");
        for (String phrase : List.of("Owner-only", "executor queue", "without extending retention",
                "10 attempts per user", "120 globally", "never interrupted")) {
            assertTrue(description.contains(phrase), phrase);
        }
        String responses = operation + ".responses";
        var errors = Set.of("400", "401", "403", "404", "409", "415", "429", "500", "503");
        assertEquals(errors.size() + 1, docs.read(responses, Map.class).size());
        String schema = ".content['application/json'].schema['$ref']";
        assertEquals("#/components/schemas/JobStatusResponse", docs.read(responses + "['200']" + schema));
        assertEquals(Set.of("Cache-Control"), docs.read(responses + "['200'].headers", Map.class).keySet());
        assertEquals("no-store", docs.read(responses + "['200'].headers['Cache-Control'].schema.example"));
        for (String code : errors) {
            String response = responses + "['" + code + "']";
            assertEquals(ERROR_SCHEMA_REF, docs.read(response + schema));
            assertEquals("no-store", docs.read(response + ".headers['Cache-Control'].schema.example"));
            assertEquals(code.equals("429"), docs.read(response + ".headers", Map.class).containsKey("Retry-After"));
        }
        assertEquals("integer", docs.read(responses + "['429'].headers['Retry-After'].schema.type"));
        assertEquals("JOB_RATE_LIMIT_EXCEEDED.", docs.read(responses + "['429'].description"));
        assertTrue(docs.read(responses + "['409'].description", String.class).contains("JOB_NOT_CANCELLABLE"));
        assertTrue(docs.read(responses + "['404'].description", String.class).contains("JOB_NOT_FOUND"));
    }

    @Test
    void shouldDocumentJobBackpressureAndCacheHeaders() throws Exception {
        var docs = getOpenApi();
        for (String path : List.of("$.paths['/api/v1/jobs/matrix'].post", "$.paths['/api/v1/jobs/{jobId}'].get",
                "$.paths['/api/v1/jobs'].get")) {
            boolean submit = path.endsWith(".post");
            String responses = path + ".responses";
            assertEquals("integer", docs.read(responses + "['429'].headers['Retry-After'].schema.type"));
            assertTrue(docs.read(path + ".description", String.class)
                .contains(submit ? "120 globally" : "600 times globally"));
            String success = submit ? "202" : "200";
            assertEquals("no-store", docs.read(responses + "['" + success + "'].headers['Cache-Control'].schema.example"));
            var codes = new java.util.ArrayList<>(List.of("400", "401", "403", "415", "429", "500", "503"));
            if (path.equals("$.paths['/api/v1/jobs'].get")) {
                assertFalse(docs.read(responses, Map.class).containsKey("404"));
            } else {
                codes.add(submit ? "413" : "404");
            }
            for (String code : codes) {
                String response = responses + "['" + code + "']";
                assertEquals(ERROR_SCHEMA_REF, docs.read(response + ".content['application/json'].schema['$ref']"));
                assertEquals("no-store", docs.read(response + ".headers['Cache-Control'].schema.example"));
            }
        }
    }

    @Test
    void shouldDocumentBoundedJsonRequestsWithoutReplacingJobErrors() throws Exception {
        var docs = getOpenApi();
        for (String path : List.of("/api/v1/auth/register", "/api/v1/auth/login", ENCRYPT_URL, DECRYPT_URL)) {
            String responses = "$.paths['" + path + "'].post.responses";
            String limit = path.contains("/auth/") ? "4096" : "393216";
            String size = docs.read(responses + "['413'].description", String.class);
            assertTrue(size.contains("REQUEST_TOO_LARGE"));
            assertTrue(size.contains(limit + " bytes"));
            assertTrue(docs.read(responses + "['415'].description", String.class)
                .contains("UNSUPPORTED_REQUEST_MEDIA_TYPE"));
            for (String code : List.of("413", "415")) {
                String response = responses + "['" + code + "']";
                assertEquals(ERROR_SCHEMA_REF, docs.read(response + ".content['application/json'].schema['$ref']"));
                assertEquals(Set.of("Cache-Control"), docs.read(response + ".headers", Map.class).keySet());
                assertEquals("no-store", docs.read(response + ".headers['Cache-Control'].schema.example"));
            }
        }
        assertTrue(docs.read("$.paths['/api/v1/jobs/matrix'].post.responses['413'].description", String.class)
            .contains("JOB_REQUEST_TOO_LARGE"));
    }

    @Test
    void shouldApplySizeChecksOnceAfterJobAndSecurityFilters(@Autowired SecurityFilterChain chain,
            @Autowired org.springframework.context.ApplicationContext context) {
        var types = chain.getFilters().stream().map(Object::getClass).toList();
        int previous = -1;
        for (Class<?> type : List.of(JobGlobalRateLimitFilter.class, BearerTokenAuthenticationFilter.class,
                AuthorizationFilter.class, JobRequestFilter.class, JsonRequestSizeFilter.class)) {
            int index = types.indexOf(type);
            assertTrue(index > previous, type.getSimpleName());
            assertEquals(index, types.lastIndexOf(type));
            previous = index;
        }
        assertTrue(context.getBeansOfType(JsonRequestSizeFilter.class).isEmpty());
    }

    @Test
    void shouldAuthenticateBeforeCheckingOversizedJson() throws Exception {
        mockMvc.perform(post(ENCRYPT_URL).contentType(MediaType.APPLICATION_JSON).content("!".repeat(393217)))
            .andExpect(status().isUnauthorized())
            .andExpect(header().exists("WWW-Authenticate"));
        mockMvc.perform(post("/api/v1/auth/login").header("Authorization", "Bearer invalid")
                .contentType(MediaType.APPLICATION_JSON).content("!".repeat(4097)))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mockMvc.perform(post("/api/v1/users/me").header("Authorization", authorizationHeader())
                .contentType(MediaType.APPLICATION_JSON).content("!".repeat(4097)))
            .andExpect(status().isForbidden());
    }

    @Test
    void shouldRejectOversizedJsonBeforeBindingAndPreserveMvcErrors() throws Exception {
        for (String path : List.of("/api/v1/auth/register", "/api/v1/auth/login", ENCRYPT_URL, DECRYPT_URL)) {
            boolean crypto = path.contains("/crypto/");
            int limit = crypto ? 393216 : 4096;
            for (String body : List.of("", "{", "{}" + " ".repeat(limit - 2), "!".repeat(limit + 1))) {
                var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
                if (crypto) {
                    request.header("Authorization", authorizationHeader());
                }
                String code = body.length() > limit ? "REQUEST_TOO_LARGE"
                    : body.length() == limit ? "VALIDATION_FAILED" : "MALFORMED_REQUEST";
                mockMvc.perform(request)
                    .andExpect(status().is(body.length() > limit ? 413 : 400))
                    .andExpect(jsonPath("$.code").value(code))
                    .andExpect(header().string("Cache-Control", "no-store"));
            }
        }
    }

    @Test
    void shouldLeaveCharsetAndMissingTypeHandlingCompatibleWithMvc() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType("application/json;charset=UTF-16")
                .content("{}".getBytes(StandardCharsets.UTF_16)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        mockMvc.perform(post("/api/v1/auth/login").content("{}"))
            .andExpect(status().isUnsupportedMediaType());
        mockMvc.perform(post(DECRYPT_URL).header("Authorization", authorizationHeader())
                .contentType(MediaType.APPLICATION_JSON).header("Content-Encoding", "gzip").content("{}"))
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.code").value("UNSUPPORTED_REQUEST_MEDIA_TYPE"));
    }

    @Test
    void shouldDocumentPasswordCapacityOnBothPublicAuthenticationOperations() throws Exception {
        DocumentContext docs = getOpenApi();
        for (String endpoint : List.of("register", "login")) {
            String response = "$.paths['/api/v1/auth/" + endpoint + "'].post.responses['503']";
            assertTrue(docs.read(response + ".description", String.class).contains("AUTH_SERVICE_UNAVAILABLE"));
            assertEquals(ERROR_SCHEMA_REF,
                docs.read(response + ".content['application/json'].schema['$ref']", String.class));
            assertEquals(Set.of("Cache-Control"), docs.read(response + ".headers", Map.class).keySet());
            assertEquals("no-store", docs.read(response + ".headers['Cache-Control'].schema.example", String.class));
        }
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
            "$.paths['/api/v1/crypto/statistics'].get",
            "$.paths['/api/v1/jobs/matrix'].post",
            "$.paths['/api/v1/jobs/{jobId}/cancel'].post",
            "$.paths['/api/v1/jobs'].get",
            "$.paths['/api/v1/jobs/{jobId}'].get"
        );

        assertEquals(9, docs.read("$.paths.*.*.security", List.class).size());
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
            "$.paths['/api/v1/crypto/statistics'].get",
            "$.paths['/api/v1/jobs/matrix'].post",
            "$.paths['/api/v1/jobs/{jobId}/cancel'].post",
            "$.paths['/api/v1/jobs'].get",
            "$.paths['/api/v1/jobs/{jobId}'].get"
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
