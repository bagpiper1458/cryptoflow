package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.AuthenticationResourceProperties;
import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.exception.InvalidCryptoInputException;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;
import io.github.bagpiper1458.cryptoflow.service.CryptoService;
import io.github.bagpiper1458.cryptoflow.service.PasswordWorkLimiter;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import tools.jackson.databind.json.JsonMapper;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.nio.charset.StandardCharsets.UTF_16;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(MariaDbTestConfiguration.class)
@DirtiesContext
class JsonRequestBoundaryIntegrationTest {

    private static final String REGISTER = "/api/v1/auth/register";
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String ENCRYPT = "/api/v1/crypto/encrypt";
    private static final String DECRYPT = "/api/v1/crypto/decrypt";

    @Autowired private MockMvc mvc;
    @Autowired private JsonMapper mapper;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private CryptoOperationRepository operations;
    @Autowired private AuthenticationResourceProperties properties;
    @MockitoSpyBean private PasswordWorkLimiter limiter;
    @MockitoSpyBean private PasswordEncoder encoder;
    @MockitoSpyBean private JwtTokenService tokens;
    @MockitoSpyBean private CryptoService crypto;
    @MockitoSpyBean private AesGcmCipher cipher;

    private final String owner = "boundary" + UUID.randomUUID().toString().replace("-", "");
    private final String input = UUID.randomUUID().toString();
    private final String candidate = owner + "new";
    private long userId;

    @BeforeEach
    void prepareUser() throws Exception {
        assertTestDatabase();
        assertStatus(auth(REGISTER, new RegisterRequest(owner, input)), 201);
        var user = users.findByUsername(owner).orElseThrow();
        userId = user.getId();
        assertTrue(user.getPasswordHash().startsWith("$2a$12$"));
        assertEquals(1, calls(limiter, "encode"));
        clearInvocations(encoder, limiter, tokens, crypto, cipher);
    }

    private void assertTestDatabase() {
        assertEquals("cryptoflow_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
    }

    @AfterEach
    void removeFixtures() {
        assertTestDatabase();
        jdbc.update("DELETE FROM crypto_operations WHERE user_id = ?", userId);
        jdbc.update("DELETE FROM users WHERE username IN (?, ?)", owner, candidate);
    }

    // Only count method names. Mockito argument diagnostics could include sensitive inputs.
    private static long calls(Object spy, String name) {
        return mockingDetails(spy).getInvocations().stream()
            .filter(call -> call.getMethod().getName().equals(name)).count();
    }

    private MvcResult send(String path, byte[] body, String bearer) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(body);
        if (bearer != null) {
            request.header("Authorization", bearer);
        }
        return mvc.perform(request).andReturn();
    }

    private MvcResult auth(String path, Object request) throws Exception {
        return send(path, mapper.writeValueAsBytes(request), null);
    }

    private static void assertStatus(MvcResult result, int status) {
        assertEquals(status, result.getResponse().getStatus());
    }

    private String field(MvcResult result, String name) throws Exception {
        assertStatus(result, 200);
        var value = mapper.readTree(result.getResponse().getContentAsByteArray()).path(name);
        assertTrue(value.isString());
        return value.asString();
    }

    private String login() throws Exception {
        String token = field(auth(LOGIN, new LoginRequest(owner, input)), "accessToken");
        assertFalse(token.isBlank());
        return "Bearer " + token;
    }

    private void assertError(MvcResult result, int status, String code, String message) throws Exception {
        assertStatus(result, status);
        var response = result.getResponse();
        assertEquals("no-store", response.getHeader("Cache-Control"));
        var error = mapper.readTree(response.getContentAsByteArray());
        assertEquals(2, error.size());
        assertTrue(code.equals(error.path("code").asString("")));
        assertTrue(message.equals(error.path("message").asString("")));
        assertFalse(error.has("accessToken"));
    }

    private void assertOversized(String path, Object request, String bearer, int limit) throws Exception {
        // Keep the original fields valid. Only JSON whitespace puts the body over the limit.
        byte[] compact = mapper.writeValueAsBytes(request);
        assertTrue(compact.length < limit);
        byte[] body = Arrays.copyOf(compact, limit + 1);
        Arrays.fill(body, compact.length, body.length, (byte) ' ');
        assertError(send(path, body, bearer), 413, "REQUEST_TOO_LARGE",
            "The request body exceeds the allowed size.");
    }

    @Test
    void oversizedRegistrationSkipsPasswordWorkAndPersistence() throws Exception {
        assertOversized(REGISTER, new RegisterRequest(candidate, input), null, 4096);
        assertEquals(0, calls(limiter, "encode"));
        assertEquals(0, calls(encoder, "encode"));
        assertFalse(users.existsByUsername(candidate));
    }

    @Test
    void oversizedKnownAndUnknownLoginsSkipVerificationAndTokenIssuance() throws Exception {
        assertFalse(users.existsByUsername(candidate));
        for (String username : new String[]{owner, candidate}) {
            assertOversized(LOGIN, new LoginRequest(username, input), null, 4096);
            assertEquals(0, calls(limiter, "matches"));
            assertEquals(0, calls(encoder, "matches"));
            assertEquals(0, calls(tokens, "generateAccessToken"));
        }
    }

    @Test
    void preservesValidationUniquenessAndCredentialDecisions() throws Exception {
        assertError(auth(REGISTER, new RegisterRequest("!", input)), 400,
            "VALIDATION_FAILED", "Invalid authentication input.");
        assertError(auth(REGISTER, new RegisterRequest(candidate, "\u754c".repeat(25))), 400,
            "VALIDATION_FAILED", "Invalid authentication input.");
        assertError(auth(REGISTER, new RegisterRequest(owner, input)), 409,
            "USERNAME_ALREADY_EXISTS", "Username already exists.");
        assertEquals(0, calls(limiter, "encode"));
        assertFalse(users.existsByUsername(candidate));
        for (String username : new String[]{owner, candidate}) {
            assertError(auth(LOGIN, new LoginRequest(username, UUID.randomUUID().toString())),
                401, "INVALID_CREDENTIALS", "Invalid username or password.");
        }
        assertEquals(2, calls(limiter, "matches"));
        assertEquals(2, calls(encoder, "matches"));
        assertEquals(0, calls(tokens, "generateAccessToken"));
        login();
        assertEquals(1, calls(tokens, "generateAccessToken"));
    }

    @Test
    void sizeRejectionPrecedesSharedPasswordSaturationAndCapacityRecovers() throws Exception {
        assertEquals(4, properties.maxConcurrentPasswordOperations());
        assertDoesNotThrow(() -> new AuthenticationResourceProperties(1));
        assertDoesNotThrow(() -> new AuthenticationResourceProperties(32));
        assertThrows(IllegalArgumentException.class, () -> new AuthenticationResourceProperties(0));
        assertThrows(IllegalArgumentException.class, () -> new AuthenticationResourceProperties(33));

        var registration = new RegisterRequest(candidate, input);
        var known = new LoginRequest(owner, input);
        var unknown = new LoginRequest(candidate, input);
        assertOversized(REGISTER, registration, null, 4096);
        assertOversized(LOGIN, known, null, 4096);

        var entered = new CountDownLatch(4);
        var release = new CountDownLatch(1);
        doAnswer(call -> {
            entered.countDown();
            assertTrue(release.await(30, SECONDS));
            return call.callRealMethod();
        }).when(encoder).matches(any(), anyString());

        var workers = Executors.newFixedThreadPool(4);
        var admitted = new ArrayList<Future<MvcResult>>();
        try {
            try {
                for (var request : new LoginRequest[]{known, unknown, known, unknown}) {
                    admitted.add(workers.submit(() -> auth(LOGIN, request)));
                }
                assertTrue(entered.await(10, SECONDS));
                assertOversized(REGISTER, registration, null, 4096);
                assertOversized(LOGIN, known, null, 4096);
                assertOversized(LOGIN, unknown, null, 4096);
                assertEquals(0, calls(limiter, "encode"));
                assertEquals(4, calls(limiter, "matches"));

                assertUnavailable(auth(REGISTER, registration));
                assertUnavailable(auth(LOGIN, known));
                assertUnavailable(auth(LOGIN, unknown));
                assertEquals(0, calls(encoder, "encode"));
                assertEquals(4, calls(encoder, "matches"));
                assertEquals(0, calls(tokens, "generateAccessToken"));
                assertFalse(users.existsByUsername(candidate));
                assertTrue(admitted.stream().noneMatch(Future::isDone));
            } finally {
                release.countDown();
            }
            for (int i = 0; i < admitted.size(); i++) {
                assertStatus(admitted.get(i).get(15, SECONDS), i % 2 == 0 ? 200 : 401);
            }
        } finally {
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(15, SECONDS));
        }
        assertEquals(2, calls(tokens, "generateAccessToken"));
        assertStatus(auth(REGISTER, registration), 201);
        login();
        assertEquals(3, calls(tokens, "generateAccessToken"));
    }

    private void assertUnavailable(MvcResult result) throws Exception {
        assertError(result, 503, "AUTH_SERVICE_UNAVAILABLE",
            "The authentication service is temporarily unavailable. Please try again later.");
        assertNull(result.getResponse().getHeader("Retry-After"));
        assertNull(result.getResponse().getHeader("WWW-Authenticate"));
    }

    private static String encode(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static String key() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        return encode(bytes);
    }

    private byte[] encrypt(String bearer, EncryptRequest request) throws Exception {
        var result = send(ENCRYPT, mapper.writeValueAsBytes(request), bearer);
        return Base64.getDecoder().decode(field(result, "payloadBase64"));
    }

    private byte[] decrypt(String bearer, DecryptRequest request) throws Exception {
        var result = send(DECRYPT, mapper.writeValueAsBytes(request), bearer);
        return Base64.getDecoder().decode(field(result, "plaintextBase64"));
    }

    @Test
    void maximumWorkloadRoundTripsAndPersistsOnlySuccessfulOperations() throws Exception {
        String bearer = login();
        String key = key();
        byte[] plaintext = "\uD83D\uDD10".repeat(16384).getBytes(UTF_8);
        byte[] aad = "\u754c".repeat(1365).concat("!").getBytes(UTF_8);
        assertEquals(65536, plaintext.length);
        assertEquals(4096, aad.length);
        assertEquals(16, Base64.getDecoder().decode(key).length);
        assertEquals(0, operations.countByUserId(userId));

        var encryption = new EncryptRequest(key, encode(plaintext), encode(aad));
        byte[] payload = encrypt(bearer, encryption);
        assertEquals(65564, payload.length);
        assertEquals(1, calls(cipher, "encrypt"));
        assertEquals(1, operations.countByUserId(userId));
        assertEquals(1, operations.countByUserIdAndOperationType(userId, OperationType.ENCRYPT));

        var decryption = new DecryptRequest(key, encode(payload), encode(aad));
        byte[] recovered = decrypt(bearer, decryption);
        assertEquals(65536, recovered.length);
        assertTrue(Arrays.equals(plaintext, recovered));
        assertEquals(1, calls(cipher, "decrypt"));
        assertEquals(2, operations.countByUserId(userId));
        assertEquals(1, operations.countByUserIdAndOperationType(userId, OperationType.DECRYPT));

        // A valid-size payload with mismatched AAD reaches JCA but must not be recorded.
        long before = operations.count();
        var mismatch = new DecryptRequest(key, encode(payload), "");
        var failed = send(DECRYPT, mapper.writeValueAsBytes(mismatch), bearer);
        assertError(failed, 400, "DECRYPTION_FAILED", "Decryption authentication failed.");
        assertEquals(2, calls(crypto, "decrypt"));
        assertEquals(2, calls(cipher, "decrypt"));
        assertEquals(before, operations.count());
    }

    @Test
    void oversizedCryptoRequestsBypassServiceAndCipher() throws Exception {
        String bearer = login();
        String key = key();
        var encryption = new EncryptRequest(key, "", "");
        byte[] payload = encrypt(bearer, encryption);
        assertEquals(28, payload.length);
        var decryption = new DecryptRequest(key, encode(payload), "");
        long before = operations.count();
        clearInvocations(crypto, cipher);
        assertOversized(ENCRYPT, encryption, bearer, 393216);
        assertNoCryptoWork(before);
        assertOversized(DECRYPT, decryption, bearer, 393216);
        assertNoCryptoWork(before);
        assertEquals(0, decrypt(bearer, decryption).length);
        assertEquals(before + 1, operations.count());
    }

    private void assertNoCryptoWork(long before) {
        assertEquals(0, calls(crypto, "encrypt"));
        assertEquals(0, calls(crypto, "decrypt"));
        assertEquals(0, calls(cipher, "encrypt"));
        assertEquals(0, calls(cipher, "decrypt"));
        assertEquals(before, operations.count());
    }

    @Test
    void dtoRejectsEncodedFieldsOverTheirCharacterLimits() throws Exception {
        String bearer = login();
        String key = key();
        String payload = encode(new byte[28]);
        String longKey = "A".repeat(25);
        String longAad = "A".repeat(5465);
        assertInvalid(bearer, new EncryptRequest(longKey, "", ""), true);
        assertInvalid(bearer, new EncryptRequest(key, "A".repeat(87385), ""), true);
        assertInvalid(bearer, new EncryptRequest(key, "", longAad), true);
        assertInvalid(bearer, new DecryptRequest(longKey, payload, ""), true);
        assertInvalid(bearer, new DecryptRequest(key, "A".repeat(87421), ""), true);
        assertInvalid(bearer, new DecryptRequest(key, payload, longAad), true);
    }

    @Test
    void decoderRejectsInvalidWorkloadsWithinDtoLimits() throws Exception {
        String bearer = login();
        String key = key();
        String payload = encode(new byte[28]);
        String excessAad = encode(new byte[4097]);
        for (int size : new int[]{15, 17}) {
            String invalidKey = encode(new byte[size]);
            assertInvalid(bearer, new EncryptRequest(invalidKey, "", ""), false);
            assertInvalid(bearer, new DecryptRequest(invalidKey, payload, ""), false);
        }
        assertInvalid(bearer, new EncryptRequest(key, encode(new byte[65537]), ""), false);
        assertInvalid(bearer, new EncryptRequest(key, "", excessAad), false);
        assertInvalid(bearer, new EncryptRequest(key, "%%%", ""), false);
        assertInvalid(bearer, new DecryptRequest(key, payload, excessAad), false);
        for (int size : new int[]{27, 65565}) {
            assertInvalid(bearer, new DecryptRequest(key, encode(new byte[size]), ""), false);
        }
    }

    private void assertInvalid(String bearer, Object request, boolean dtoFailure) throws Exception {
        String path = request instanceof EncryptRequest ? ENCRYPT : DECRYPT;
        byte[] body = mapper.writeValueAsBytes(request);
        assertTrue(body.length < 393216);
        long before = operations.count();
        var result = send(path, body, bearer);
        if (dtoFailure) {
            assertError(result, 400, "VALIDATION_FAILED", "Request validation failed.");
            assertTrue(result.getResolvedException() instanceof MethodArgumentNotValidException);
        } else {
            assertError(result, 400, "INVALID_CRYPTO_INPUT", "Invalid cryptographic input.");
            assertTrue(result.getResolvedException() instanceof InvalidCryptoInputException);
        }
        assertNoCryptoWork(before);
    }

    @Test
    void preservesUtf16BindingWithUnknownAndRepeatedFields() throws Exception {
        String bearer = login();
        String key = key();
        byte[] data = "\u754c\uD83D\uDD10".getBytes(UTF_8);
        // Repeat a property before all record constructor arguments are bound.
        String json = """
            {"extra":true,"plaintextBase64":"","plaintextBase64":"%s","keyBase64":"%s","aadBase64":""}
            """.formatted(encode(data), key);
        var result = mvc.perform(post(ENCRYPT).header("Authorization", bearer)
            .contentType("application/json;charset=UTF-16").content(json.getBytes(UTF_16))).andReturn();
        String payload = field(result, "payloadBase64");
        assertTrue(Arrays.equals(data, decrypt(bearer, new DecryptRequest(key, payload, ""))));
        assertEquals(2, operations.countByUserId(userId));
    }
}
