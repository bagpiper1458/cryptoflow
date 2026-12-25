package io.github.bagpiper1458.cryptoflow.security;

import io.github.bagpiper1458.cryptoflow.config.JwtConfiguration;
import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginResponse;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationHistoryResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationStatisticsResponse;
import io.github.bagpiper1458.cryptoflow.dto.user.UserProfileResponse;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.service.AuthService;

import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static io.github.bagpiper1458.cryptoflow.entity.OperationType.DECRYPT;
import static io.github.bagpiper1458.cryptoflow.entity.OperationType.ENCRYPT;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(MariaDbTestConfiguration.class)
class AuthenticationConcurrencyIntegrationTest {

    private static final int WORKERS = 4;
    private static final String LOGIN = "/api/v1/auth/login";
    private static final String PROFILE = "/api/v1/users/me";
    private static final String CRYPTO = "/api/v1/crypto/";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private AuthService authService;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private AesGcmCipher cipher;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CryptoOperationRepository operationRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final SecureRandom random = new SecureRandom();
    private final Set<Long> userIds = new HashSet<>();
    private final ThreadLocal<List<Long>> requestWrites = new ThreadLocal<>();
    private ExecutorService workers;

    private record Account(Long id, LoginRequest credentials) {}
    private record Session(Account account, Jwt jwt) {}
    private record Ownership(Long owner, OperationType type) {}

    @FunctionalInterface
    private interface Request {
        void run() throws Exception;
    }

    @BeforeEach
    void assertTestDatabase() {
        assertEquals("cryptoflow_test",
            jdbcTemplate.queryForObject("SELECT DATABASE()", String.class));
    }

    @AfterEach
    void cleanUp() {
        if (workers != null) {
            assertTrue(workers.isTerminated(), "Workers still active, skipping cleanup");
        }
        assertTestDatabase();
        for (long id : userIds) {
            jdbcTemplate.update("DELETE FROM crypto_operations WHERE user_id = ?", id);
        }
        userRepository.deleteAllById(userIds);
    }

    @Test
    void shouldAuthenticateDifferentUsersConcurrently() throws Exception {
        Set<String> tokenIds = ConcurrentHashMap.newKeySet();
        List<Request> requests = new ArrayList<>();
        for (int i = 0; i < WORKERS; i++) {
            Account account = register();
            requests.add(() -> {
                Session session = login(account);
                assertTrue(tokenIds.add(session.jwt().getId()), "Repeated JWT ID");
                assertProfile(session);
            });
        }
        runConcurrently(requests);
        assertEquals(WORKERS, tokenIds.size());
    }

    @Test
    void shouldResolveCorrectPrincipalForConcurrentRequests() throws Exception {
        Session a = signedSession();
        Session b = signedSession();
        Session c = signedSession();
        Map<Long, Ownership> expected = new HashMap<>();
        seedHistory(a, expected, ENCRYPT, ENCRYPT, ENCRYPT, ENCRYPT, DECRYPT);
        seedHistory(b, expected, ENCRYPT, DECRYPT, DECRYPT, DECRYPT);
        seedHistory(c, expected, ENCRYPT, ENCRYPT, DECRYPT);
        Map<Long, Ownership> before = snapshot();
        assertTrue(before.entrySet().containsAll(expected.entrySet()));

        runConcurrently(List.of(
            () -> assertProfile(a), () -> assertHistory(b, expected),
            () -> assertStatistics(c, expected), () -> assertHistory(a, expected),
            () -> assertProfile(b), () -> assertHistory(c, expected),
            () -> assertStatistics(a, expected), () -> assertStatistics(b, expected),
            () -> assertProfile(c)
        ));
        assertEquals(before, snapshot());
    }

    @Test
    void shouldNotLeakAuthenticationBetweenRequests() throws Exception {
        Session a = signedSession();
        Session b = signedSession();
        String invalid = tamperSignature(b.jwt().getTokenValue());
        List<Request> sequences = new ArrayList<>();
        for (int i = 0; i < WORKERS; i++) {
            sequences.add(() -> {
                // A single synchronous task keeps all five requests on the same thread.
                Thread worker = Thread.currentThread();
                assertProfile(a);
                assertUnauthorized(get(PROFILE), null);
                assertProfile(b);
                assertUnauthorized(get(PROFILE), invalid);
                assertProfile(a);
                assertSame(worker, Thread.currentThread());
            });
        }
        runConcurrently(sequences);
    }

    @Test
    void shouldIsolateValidAndInvalidAuthenticationRequests() throws Exception {
        Session a = signedSession();
        Session b = signedSession();
        LoginRequest wrong = new LoginRequest(
            a.account().credentials().username(), b.account().credentials().password()
        );
        LoginRequest unknown = new LoginRequest(username(), UUID.randomUUID().toString());
        String expired = expiredToken(a.account());
        String tampered = tamperSignature(b.jwt().getTokenValue());
        Map<Long, Ownership> before = snapshot();

        runConcurrently(List.of(
            // The four barrier participants include successes and failures on both paths.
            () -> login(a.account()),
            () -> assertInvalidLogin(wrong),
            () -> assertProfile(b),
            () -> assertUnauthorized(get(PROFILE), null),

            () -> login(b.account()),
            () -> assertInvalidLogin(unknown),
            () -> assertProfile(a),
            () -> assertUnauthorized(get(PROFILE), "invalid-token"),
            () -> assertUnauthorized(get(PROFILE), expired),
            () -> assertUnauthorized(get(PROFILE), tampered),
            () -> assertUnauthorized(cryptoRequest(ENCRYPT), null),
            () -> assertUnauthorized(cryptoRequest(DECRYPT), tampered)
        ));
        assertEquals(before, snapshot(), "Unauthorized requests changed operation history");
    }

    @Test
    void shouldPreserveUserOwnershipAcrossConcurrentAuthenticatedRequests() throws Exception {
        Session a = login(register());
        Session b = login(register());
        Session c = login(register());
        Map<Long, Ownership> before = snapshot();
        Map<Long, Ownership> expected = new ConcurrentHashMap<>();
        List<Request> requests = List.of(
            () -> operate(a, ENCRYPT, expected), () -> operate(b, DECRYPT, expected),
            () -> operate(c, ENCRYPT, expected), () -> operate(a, DECRYPT, expected),
            () -> operate(b, ENCRYPT, expected), () -> operate(a, ENCRYPT, expected),
            () -> operate(c, ENCRYPT, expected), () -> operate(b, DECRYPT, expected),
            () -> operate(a, ENCRYPT, expected)
        );

        // Observe generated IDs without replacing the repository or its transaction.
        MethodInterceptor observeSave = invocation -> {
            Object result = invocation.proceed();
            List<Long> ids = requestWrites.get();
            if (ids != null && invocation.getMethod().getName().equals("save")
                    && result instanceof CryptoOperation saved) {
                ids.add(saved.getId());
            }
            return result;
        };
        Advised proxy = (Advised) operationRepository;
        proxy.addAdvice(0, observeSave);
        try {
            runConcurrently(requests);
        } finally {
            proxy.removeAdvice(observeSave);
        }

        assertEquals(requests.size(), expected.size());
        Map<Long, Ownership> committed = new HashMap<>(before);
        expected.forEach((id, row) -> assertNull(committed.put(id, row), "Reused operation ID"));
        assertEquals(committed, snapshot());
        for (Session session : List.of(a, b, c)) {
            assertProfile(session);
            assertHistory(session, expected);
            assertStatistics(session, expected);
        }
    }

    private static String username() {
        return "auth_" + UUID.randomUUID().toString().replace("-", "");
    }

    private Account register() {
        LoginRequest credentials = new LoginRequest(username(), UUID.randomUUID().toString());
        Long id = authService.register(new RegisterRequest(
            credentials.username(), credentials.password()
        )).id();
        assertTrue(userIds.add(id), "Duplicate fixture user ID");
        return new Account(id, credentials);
    }

    private Session signedSession() {
        Account account = register();
        String token = jwtTokenService.generateAccessToken(account.id());
        return new Session(account, jwtDecoder.decode(token));
    }

    private Session login(Account account) throws Exception {
        LoginResponse response = success(jsonPost(LOGIN, account.credentials()), LoginResponse.class);
        assertTrue("Bearer".equals(response.tokenType()), "Unexpected token type");
        assertEquals(JwtConfiguration.ACCESS_TOKEN_TTL_SECONDS, response.expiresIn());
        assertTrue(response.accessToken() != null && !response.accessToken().isBlank());

        Jwt jwt = jwtDecoder.decode(response.accessToken());
        assertTrue("HS256".equals(jwt.getHeaders().get("alg")));
        assertTrue("JWT".equals(jwt.getHeaders().get("typ")));
        assertTrue(JwtConfiguration.ISSUER.equals(jwt.getClaimAsString("iss")));
        assertEquals(List.of(JwtConfiguration.AUDIENCE), jwt.getAudience());
        assertEquals(account.id().toString(), jwt.getSubject());
        assertTrue(jwt.getId() != null && !jwt.getId().isBlank());
        assertNotNull(jwt.getIssuedAt());
        assertNotNull(jwt.getExpiresAt());
        assertTrue(jwt.getExpiresAt().isAfter(Instant.now()));
        assertEquals(Duration.ofSeconds(response.expiresIn()),
            Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt()));
        assertFalse(jwt.hasClaim("password") || jwt.hasClaim("passwordHash"));
        return new Session(account, jwt);
    }

    private String expiredToken(Account account) {
        // Keep the normal lifetime, but expire well beyond the default 60-second skew.
        Instant expiry = Instant.now().minus(Duration.ofMinutes(10));
        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(JwtConfiguration.ISSUER)
            .subject(account.id().toString())
            .audience(List.of(JwtConfiguration.AUDIENCE))
            .issuedAt(expiry.minusSeconds(JwtConfiguration.ACCESS_TOKEN_TTL_SECONDS))
            .expiresAt(expiry)
            .id(UUID.randomUUID().toString())
            .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        assertThrows(JwtValidationException.class, () -> jwtDecoder.decode(token));
        return token;
    }

    private static String tamperSignature(String token) {
        int offset = token.lastIndexOf('.') + 1;
        byte[] original = Base64.getUrlDecoder().decode(token.substring(offset));
        byte[] modified = original.clone();
        modified[0] ^= 1;
        String signature = Base64.getUrlEncoder().withoutPadding().encodeToString(modified);
        assertFalse(Arrays.equals(original, Base64.getUrlDecoder().decode(signature)));
        return token.substring(0, offset) + signature;
    }

    private MockHttpServletRequestBuilder jsonPost(String path, Object body) {
        return post(path).contentType(MediaType.APPLICATION_JSON)
            .content(jsonMapper.writeValueAsBytes(body));
    }

    private ResultActions perform(MockHttpServletRequestBuilder request) throws Exception {
        ResultActions result = mockMvc.perform(request);
        // Inspect the invoking thread immediately, before making another request.
        assertTrue(SecurityContextHolder.getContext().getAuthentication() == null,
            "Authentication remained on the request thread");
        return result.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(header().string("Cache-Control", "no-store"));
    }

    private <T> T success(MockHttpServletRequestBuilder request, Class<T> type) throws Exception {
        byte[] body = perform(request).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        return jsonMapper.readValue(body, type);
    }

    private void assertInvalidLogin(LoginRequest credentials) throws Exception {
        assertFailure(perform(jsonPost(LOGIN, credentials)),
            "INVALID_CREDENTIALS", "Invalid username or password.");
    }

    private void assertUnauthorized(MockHttpServletRequestBuilder request, String token)
            throws Exception {
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        ResultActions result = perform(request);
        assertFailure(result, "UNAUTHORIZED",
            "Authentication is required or the access token is invalid.");
        result.andExpect(header().string("WWW-Authenticate",
            token == null ? "Bearer" : "Bearer error=\"invalid_token\""));
    }

    private void assertFailure(ResultActions result, String code, String message) throws Exception {
        byte[] body = result.andExpect(status().isUnauthorized())
            .andReturn().getResponse().getContentAsByteArray();
        assertTrue(Map.of("code", code, "message", message).equals(
            jsonMapper.readValue(body, Map.class)), "Unexpected error response for " + code);
    }

    private static MockHttpServletRequestBuilder authenticatedGet(Session session, String path) {
        return get(path).header("Authorization", "Bearer " + session.jwt().getTokenValue());
    }

    private void assertProfile(Session session) throws Exception {
        UserProfileResponse profile = success(
            authenticatedGet(session, PROFILE), UserProfileResponse.class
        );
        assertEquals(session.account().id(), profile.id());
        assertEquals(session.account().credentials().username(), profile.username());
    }

    private void seedHistory(Session session, Map<Long, Ownership> expected, OperationType... types) {
        Long owner = session.account().id();
        for (OperationType type : types) {
            CryptoOperation saved = operationRepository.saveAndFlush(
                new CryptoOperation(owner, type, LocalDateTime.now(ZoneOffset.UTC))
            );
            assertNull(expected.put(saved.getId(), new Ownership(owner, type)));
        }
    }

    private Map<Long, Ownership> snapshot() {
        Map<Long, Ownership> rows = new HashMap<>();
        for (CryptoOperation operation : operationRepository.findAll()) {
            assertNotNull(operation.getId());
            assertNull(rows.put(operation.getId(),
                new Ownership(operation.getUserId(), operation.getOperationType())));
        }
        return rows;
    }

    private void assertHistory(Session session, Map<Long, Ownership> expected) throws Exception {
        OperationHistoryResponse history = success(
            authenticatedGet(session, CRYPTO + "operations"), OperationHistoryResponse.class
        );
        Map<Long, OperationType> owned = new HashMap<>();
        expected.forEach((id, row) -> {
            if (session.account().id().equals(row.owner())) {
                owned.put(id, row.type());
            }
        });
        assertEquals(owned.size(), history.totalElements());
        assertFalse(history.hasNext());
        Map<Long, OperationType> actual = new HashMap<>();
        for (OperationResponse item : history.operations()) {
            assertNull(actual.put(item.id(), item.operationType()), "Duplicate history ID");
        }
        assertEquals(owned, actual);
    }

    private void assertStatistics(Session session, Map<Long, Ownership> expected) throws Exception {
        OperationStatisticsResponse stats = success(
            authenticatedGet(session, CRYPTO + "statistics"), OperationStatisticsResponse.class
        );
        Long owner = session.account().id();
        long encryptions = expected.values().stream()
            .filter(new Ownership(owner, ENCRYPT)::equals).count();
        long decryptions = expected.values().stream()
            .filter(new Ownership(owner, DECRYPT)::equals).count();
        assertEquals(new OperationStatisticsResponse(
            encryptions + decryptions, encryptions, decryptions
        ), stats);
    }

    private void operate(Session session, OperationType type, Map<Long, Ownership> expected)
            throws Exception {
        MockHttpServletRequestBuilder request = cryptoRequest(type)
            .header("Authorization", "Bearer " + session.jwt().getTokenValue());
        List<Long> ids = new ArrayList<>();
        requestWrites.set(ids);
        try {
            perform(request).andExpect(status().isOk());
            assertEquals(1, ids.size(), "Expected one operation per authenticated request");
            assertNull(expected.putIfAbsent(ids.getFirst(), new Ownership(session.account().id(), type)),
                "Duplicate generated ID");
        } finally {
            requestWrites.remove();
        }
    }

    private MockHttpServletRequestBuilder cryptoRequest(OperationType type) throws Exception {
        byte[] key = bytes(AesGcmCipher.KEY_SIZE);
        byte[] message = bytes(32);
        byte[] aad = bytes(12);
        Base64.Encoder encoder = Base64.getEncoder();
        String encodedKey = encoder.encodeToString(key);
        String encodedAad = encoder.encodeToString(aad);
        if (type == ENCRYPT) {
            return jsonPost(CRYPTO + "encrypt", new EncryptRequest(
                encodedKey, encoder.encodeToString(message), encodedAad
            ));
        }
        byte[] payload = cipher.encrypt(key, message, aad);
        return jsonPost(CRYPTO + "decrypt", new DecryptRequest(
            encodedKey, encoder.encodeToString(payload), encodedAad
        ));
    }

    private byte[] bytes(int length) {
        byte[] value = new byte[length];
        random.nextBytes(value);
        return value;
    }

    private void runConcurrently(List<Request> requests) throws InterruptedException {
        assertTrue(requests.size() >= WORKERS);
        CyclicBarrier start = new CyclicBarrier(WORKERS);
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            Request request = requests.get(i);
            boolean firstGroup = i < WORKERS;
            tasks.add(() -> {
                if (firstGroup) {
                    start.await(10, TimeUnit.SECONDS);
                }
                request.run();
                return null;
            });
        }

        workers = Executors.newFixedThreadPool(WORKERS);
        try {
            // Timed invokeAll shares one deadline. Every returned future is done or cancelled.
            List<Future<Void>> results = workers.invokeAll(tasks, 30, TimeUnit.SECONDS);
            assertAll(results.stream().map(result -> () -> result.get()));
        } finally {
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(15, TimeUnit.SECONDS),
                "Authentication workers did not terminate");
        }
    }
}
