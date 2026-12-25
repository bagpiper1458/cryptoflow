package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationHistoryResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationResponse;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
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
class CryptoConcurrencyIntegrationTest {

    private static final int WORKERS = 8;
    private static final String API = "/api/v1/crypto/";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JwtTokenService jwtTokenService;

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
    private final Map<Long, ExpectedOperation> expectedById = new ConcurrentHashMap<>();
    private ExecutorService workers;

    private record Counts(int encryptions, int decryptions) {}
    private record ExpectedOperation(long owner, OperationType type) {}
    private record StoredOperation(Long owner, OperationType type, LocalDateTime createdAt) {}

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
    void shouldRecordAllConcurrentEncryptions() throws Exception {
        verifyBatch(Map.of(createUser(), new Counts(16, 0)));
    }

    @Test
    void shouldRecordAllConcurrentDecryptions() throws Exception {
        verifyBatch(Map.of(createUser(), new Counts(0, 16)));
    }

    @Test
    void shouldPreserveOperationTypesDuringMixedRequests() throws Exception {
        verifyBatch(Map.of(createUser(), new Counts(9, 7)));
    }

    @Test
    void shouldIsolateConcurrentOperationsBetweenUsers() throws Exception {
        verifyBatch(Map.of(
            createUser(), new Counts(6, 1),
            createUser(), new Counts(2, 6),
            createUser(), new Counts(3, 2)
        ));
    }

    @Test
    void shouldRecordOnlySuccessfulConcurrentOperations() throws Exception {
        long userId = createUser();
        String token = jwtTokenService.generateAccessToken(userId);
        byte[] key = bytes(16);
        byte[] aad = bytes(12);
        byte[] message = bytes(32);
        byte[] payload = cipher.encrypt(key, message, aad);
        byte[] wrongKey = key.clone();
        byte[] wrongAad = aad.clone();
        byte[] tampered = payload.clone();
        wrongKey[0] ^= 1;
        wrongAad[0] ^= 1;
        tampered[tampered.length - 1] ^= 1;

        String invalidInput = "INVALID_CRYPTO_INPUT";
        String badTag = "DECRYPTION_FAILED";
        verifyBatch(Map.of(userId, new Counts(5, 4)), List.of(
            rejected(token, new EncryptRequest(base64(bytes(15)), base64(message),
                base64(aad)), invalidInput),
            rejected(token, new EncryptRequest(base64(key), "%%%", base64(aad)), invalidInput),
            rejected(token, decryptRequest(key, payload, wrongAad), badTag),
            rejected(token, decryptRequest(wrongKey, payload, aad), badTag),
            rejected(token, decryptRequest(key, tampered, aad), badTag),
            rejected(null, encryptRequest(key, message, aad), "UNAUTHORIZED"),
            rejected("invalid-token", encryptRequest(key, message, aad), "UNAUTHORIZED")
        ));
    }

    @Test
    void shouldPreserveConcurrentOperationRecordIntegrity() throws Exception {
        long first = createUser();
        long second = createUser();
        long third = createUser();
        // Keep an existing row in the snapshot to detect updates and deletions.
        operationRepository.saveAndFlush(new CryptoOperation(
            first, DECRYPT, LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1)
        ));

        verifyBatch(Map.of(
            first, new Counts(9, 3),
            second, new Counts(2, 8),
            third, new Counts(6, 4)
        ));
    }

    private long createUser() {
        String username = "crypto_" + UUID.randomUUID().toString().replace("-", "");
        // Only JWT authentication is used. These users have no usable login password.
        User user = userRepository.saveAndFlush(
            new User(username, "disabled", LocalDateTime.now(ZoneOffset.UTC))
        );
        userIds.add(user.getId());
        return user.getId();
    }

    private void verifyBatch(Map<Long, Counts> expected) throws Exception {
        verifyBatch(expected, List.of());
    }

    private void verifyBatch(Map<Long, Counts> expected, List<Callable<Void>> failures)
            throws Exception {
        Map<Long, StoredOperation> before = snapshot();
        List<Callable<Void>> requests = new ArrayList<>();
        // Interleave users and operation types before dispatching the first wave.
        int rounds = expected.values().stream()
            .mapToInt(c -> Math.max(c.encryptions(), c.decryptions())).max().orElseThrow();
        for (int i = 0; i < rounds; i++) {
            for (var entry : expected.entrySet()) {
                if (i < entry.getValue().encryptions()) {
                    requests.add(successful(entry.getKey(), ENCRYPT));
                }
                if (i < entry.getValue().decryptions()) {
                    requests.add(successful(entry.getKey(), DECRYPT));
                }
            }
        }
        int successes = requests.size();
        for (int i = 0; i < failures.size(); i++) {
            requests.add(Math.min(2 * i + 1, requests.size()), failures.get(i));
        }

        LocalDateTime start = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
        runConcurrently(requests);
        LocalDateTime end = LocalDateTime.now(ZoneOffset.UTC);
        Map<Long, StoredOperation> after = snapshot();

        assertEquals(successes, expectedById.size());
        assertEquals(before.size() + successes, after.size());
        before.forEach((id, row) -> assertEquals(row, after.get(id)));
        Map<Long, StoredOperation> added = new HashMap<>(after);
        added.keySet().removeAll(before.keySet());
        assertEquals(expectedById.keySet(), added.keySet());
        added.forEach((id, row) -> {
            ExpectedOperation operation = expectedById.get(id);
            assertEquals(operation.owner(), row.owner());
            assertEquals(operation.type(), row.type());
            assertNotNull(row.createdAt());
            assertFalse(row.createdAt().isBefore(start));
            assertFalse(row.createdAt().isAfter(end));
        });
        for (var entry : expected.entrySet()) {
            long id = entry.getKey();
            Counts counts = entry.getValue();
            assertEquals(counts.encryptions(), count(added, id, ENCRYPT));
            assertEquals(counts.decryptions(), count(added, id, DECRYPT));
            assertHistory(id, after);
        }
    }

    private Callable<Void> successful(long owner, OperationType type)
            throws GeneralSecurityException {
        byte[] key = bytes(16);
        byte[] aad = bytes(12);
        byte[] message = bytes(32);
        String token = jwtTokenService.generateAccessToken(owner);
        // Direct core calls for fixtures and response verification never record operations.
        Object body = type == ENCRYPT
            ? encryptRequest(key, message, aad)
            : decryptRequest(key, cipher.encrypt(key, message, aad), aad);

        return () -> {
            byte[] json = perform(token, body, new ExpectedOperation(owner, type))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
            byte[] actual;
            if (type == ENCRYPT) {
                EncryptResponse result = jsonMapper.readValue(json, EncryptResponse.class);
                byte[] payload = Base64.getDecoder().decode(result.payloadBase64());
                assertEquals(message.length + 28, payload.length);
                actual = cipher.decrypt(key, payload, aad);
            } else {
                DecryptResponse result = jsonMapper.readValue(json, DecryptResponse.class);
                actual = Base64.getDecoder().decode(result.plaintextBase64());
            }
            assertTrue(Arrays.equals(message, actual), "Response did not match its request");
            return null;
        };
    }

    private Callable<Void> rejected(String token, Object body, String code) {
        return () -> {
            ResultActions response = perform(token, body, null);
            if (code.equals("UNAUTHORIZED")) {
                response.andExpect(status().isUnauthorized())
                    .andExpect(header().string("WWW-Authenticate",
                        token == null ? "Bearer" : "Bearer error=\"invalid_token\""));
            } else {
                response.andExpect(status().isBadRequest());
            }
            String message = switch (code) {
                case "INVALID_CRYPTO_INPUT" -> "Invalid cryptographic input.";
                case "DECRYPTION_FAILED" -> "Decryption authentication failed.";
                case "UNAUTHORIZED" ->
                    "Authentication is required or the access token is invalid.";
                default -> throw new AssertionError("Unknown error contract");
            };
            Map<?, ?> error = jsonMapper.readValue(
                response.andReturn().getResponse().getContentAsByteArray(), Map.class
            );
            assertTrue(Map.of("code", code, "message", message).equals(error),
                "Unexpected error response for " + code);
            return null;
        };
    }

    private ResultActions perform(String token, Object body, ExpectedOperation expected)
            throws Exception {
        String path = body instanceof EncryptRequest ? "encrypt" : "decrypt";
        MockHttpServletRequestBuilder request = post(API + path)
            .contentType(MediaType.APPLICATION_JSON)
            .content(jsonMapper.writeValueAsBytes(body));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }

        List<Long> ids = new ArrayList<>();
        requestWrites.set(ids);
        try {
            ResultActions response = mockMvc.perform(request)
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string("Cache-Control", "no-store"));
            if (expected == null) {
                assertTrue(ids.isEmpty(), "Rejected request saved an operation");
            } else {
                assertEquals(1, ids.size(), "Expected one save per successful request");
                assertNull(expectedById.putIfAbsent(ids.getFirst(), expected),
                    "Operation ID reused across requests");
            }
            return response;
        } finally {
            requestWrites.remove();
        }
    }

    private void runConcurrently(List<Callable<Void>> requests) throws InterruptedException {
        // Correlate each synchronous MockMvc call with its real repository-generated IDs.
        MethodInterceptor observeSave = invocation -> {
            Object result = invocation.proceed();
            List<Long> ids = requestWrites.get();
            if (ids != null && invocation.getMethod().getName().equals("save")
                    && result instanceof CryptoOperation saved) {
                ids.add(saved.getId());
            }
            return result;
        };

        int size = Math.min(WORKERS, requests.size());
        CyclicBarrier start = new CyclicBarrier(size);
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < requests.size(); i++) {
            Callable<Void> request = requests.get(i);
            // Only the first wave waits. A partial final wave must never block.
            if (i < size) {
                tasks.add(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    return request.call();
                });
            } else {
                tasks.add(request);
            }
        }

        Advised proxy = (Advised) operationRepository;
        proxy.addAdvice(0, observeSave);
        try {
            workers = Executors.newFixedThreadPool(size);
            List<Future<Void>> results = workers.invokeAll(tasks, 30, TimeUnit.SECONDS);
            // Timed invokeAll returns only completed or cancelled futures.
            assertAll(results.stream().map(result -> () -> result.get()));
        } finally {
            try {
                if (workers != null) {
                    workers.shutdownNow();
                    assertTrue(workers.awaitTermination(15, TimeUnit.SECONDS));
                }
            } finally {
                proxy.removeAdvice(observeSave);
            }
        }
    }

    private Map<Long, StoredOperation> snapshot() {
        Map<Long, StoredOperation> rows = new HashMap<>();
        for (CryptoOperation operation : operationRepository.findAll()) {
            assertNotNull(operation.getId());
            StoredOperation row = new StoredOperation(
                operation.getUserId(), operation.getOperationType(), operation.getCreatedAt()
            );
            assertNull(rows.put(operation.getId(), row), "Duplicate operation ID");
        }
        return rows;
    }

    private static long count(Map<Long, StoredOperation> rows, long owner, OperationType type) {
        return rows.values().stream()
            .filter(row -> row.owner() == owner && row.type() == type)
            .count();
    }

    private void assertHistory(long owner, Map<Long, StoredOperation> rows) throws Exception {
        byte[] json = mockMvc.perform(get(API + "operations")
                .param("size", "100")
                .header("Authorization", "Bearer " + jwtTokenService.generateAccessToken(owner)))
            .andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        OperationHistoryResponse history = jsonMapper.readValue(json, OperationHistoryResponse.class);
        Set<Long> expected = new HashSet<>();
        rows.forEach((id, row) -> {
            if (Long.valueOf(owner).equals(row.owner())) {
                expected.add(id);
            }
        });
        assertEquals(expected.size(), history.totalElements());
        assertFalse(history.hasNext());
        Set<Long> actual = new HashSet<>();
        for (OperationResponse item : history.operations()) {
            assertTrue(actual.add(item.id()), "Duplicate history entry");
            StoredOperation row = rows.get(item.id());
            assertNotNull(row);
            assertEquals(owner, row.owner());
            assertEquals(row.type(), item.operationType());
            assertEquals(row.createdAt().toInstant(ZoneOffset.UTC), item.createdAt());
        }
        assertEquals(expected, actual);
    }

    private byte[] bytes(int length) {
        byte[] value = new byte[length];
        random.nextBytes(value);
        return value;
    }

    private static String base64(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }

    private static EncryptRequest encryptRequest(byte[] key, byte[] message, byte[] aad) {
        return new EncryptRequest(base64(key), base64(message), base64(aad));
    }

    private static DecryptRequest decryptRequest(byte[] key, byte[] payload, byte[] aad) {
        return new DecryptRequest(base64(key), base64(payload), base64(aad));
    }
}
