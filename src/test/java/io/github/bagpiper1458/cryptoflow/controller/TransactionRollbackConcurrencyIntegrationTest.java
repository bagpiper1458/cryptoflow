package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationHistoryResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationStatisticsResponse;
import io.github.bagpiper1458.cryptoflow.dto.user.UserProfileResponse;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManager;
import org.aopalliance.intercept.MethodInterceptor;
import org.aopalliance.intercept.MethodInvocation;
import org.hibernate.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.Advisor;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import javax.sql.DataSource;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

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
class TransactionRollbackConcurrencyIntegrationTest {

    private static final int WORKERS = 4;
    private static final String API = "/api/v1/crypto/";
    private static final String COUNTS = "countByUserIdAndOperationType";
    private static final String HISTORY = "findByUserIdOrderByCreatedAtDescIdDesc";
    private static final Comparator<OperationResponse> NEWEST_FIRST = Comparator
        .comparing(OperationResponse::createdAt).thenComparing(OperationResponse::id).reversed();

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

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private DataSource dataSource;

    private final SecureRandom random = new SecureRandom();
    private final Set<Long> userIds = new HashSet<>();
    private final LocalDateTime fixtureTime = LocalDateTime.now(ZoneOffset.UTC).minusDays(1);
    private final ThreadLocal<Attempt> current = new ThreadLocal<>();
    private final AtomicInteger independentReads = new AtomicInteger();
    private Attempt held;
    private ExecutorService workers;

    private record Row(Long owner, OperationResponse item) {}

    @FunctionalInterface
    private interface Request {
        void run() throws Exception;
    }

    private static final class InjectedFailure extends DataAccessResourceFailureException {
        InjectedFailure() {
            super("Test-only failure after verified insert");
        }
    }

    private static final class Attempt implements TransactionSynchronization {
        final long owner;
        final OperationType type;
        final boolean fail;
        Request afterInsert = () -> {};
        long connectionId;
        Row saved;
        InjectedFailure injected;
        int commits;
        int completions;
        volatile int outcome = -1;

        Attempt(long owner, OperationType type, boolean fail) {
            this.owner = owner;
            this.type = type;
            this.fail = fail;
        }

        @Override
        public void afterCommit() {
            commits++;
        }

        @Override
        public void afterCompletion(int status) {
            completions++;
            outcome = status;
        }

        void assertCompleted() {
            assertNotNull(saved, "Missing verified INSERT");
            assertEquals(1, completions);
            assertEquals(fail ? STATUS_ROLLED_BACK : STATUS_COMMITTED, outcome);
            assertEquals(fail ? 0 : 1, commits);
            assertEquals(fail, injected != null);
        }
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
    void shouldRollbackOperationAfterDatabaseInsert() throws Exception {
        long owner = createUser(1, 1);
        Map<Long, Row> baseline = freshSnapshot();
        Attempt failed = new Attempt(owner, ENCRYPT, true);
        runBatch(() -> write(failed));
        assertFinalState(baseline, failed);
    }

    @Test
    void shouldIsolateConcurrentCommitAndRollbackForSameUser() throws Exception {
        long owner = createUser(2, 1);
        Map<Long, Row> baseline = freshSnapshot();
        Attempt failed = new Attempt(owner, ENCRYPT, true);
        Attempt first = new Attempt(owner, ENCRYPT, false);
        Attempt second = new Attempt(owner, DECRYPT, false);
        Attempt third = new Attempt(owner, ENCRYPT, false);

        whileInserted(failed, () -> {
            assertEquals(withCommitted(baseline, first, second, third), freshSnapshot());
        }, () -> write(first), () -> write(second), () -> write(third));

        assertFinalState(withCommitted(baseline, first, second, third), failed);
    }

    @Test
    void shouldHideUncommittedAndRolledBackOperations() throws Exception {
        long a = createUser(3, 1);
        long b = createUser(1, 2);
        Map<Long, Row> baseline = freshSnapshot();
        Attempt failed = new Attempt(a, ENCRYPT, true);
        Attempt success = new Attempt(b, DECRYPT, false);

        whileInserted(failed, () -> {
            assertEquals(withCommitted(baseline, success), freshSnapshot());
        }, () -> assertQueries(a, baseline), () -> {
            write(success);
            assertQueries(b, withCommitted(baseline, success));
        });
        assertEquals(6, independentReads.get(), "Two counts and one history query per user");
        assertFinalState(withCommitted(baseline, success), failed);
    }

    @Test
    void shouldRecoverAfterTransactionFailureOnReusedThread() throws Exception {
        long a = createUser(0, 0);
        long b = createUser(0, 0);
        Map<Long, Row> baseline = freshSnapshot();
        Attempt failed = new Attempt(a, ENCRYPT, true);
        Attempt first = new Attempt(b, ENCRYPT, false);
        Attempt second = new Attempt(a, DECRYPT, false);

        runBatch(() -> {
            Thread worker = Thread.currentThread();
            write(failed);
            for (Attempt next : List.of(first, second)) {
                assertSame(worker, Thread.currentThread());
                write(next);
                UserProfileResponse profile = read(next.owner, "/api/v1/users/me", UserProfileResponse.class);
                assertEquals(next.owner, profile.id());
                assertSame(worker, Thread.currentThread());
            }
        });
        assertFinalState(withCommitted(baseline, first, second), failed);
    }

    // All peers start only after the writer has read its own INSERT over JDBC. The last
    // peer checks committed state in a new transaction before allowing fault injection.
    private void whileInserted(Attempt failed, Request verify, Request... peers) throws Exception {
        CompletableFuture<Void> inserted = new CompletableFuture<>();
        CompletableFuture<Void> release = new CompletableFuture<>();
        AtomicInteger remaining = new AtomicInteger(peers.length);
        failed.afterInsert = () -> {
            inserted.complete(null);
            release.get(10, TimeUnit.SECONDS);
        };
        List<Request> requests = new ArrayList<>();
        requests.add(() -> {
            try {
                write(failed);
            } finally {
                inserted.completeExceptionally(new IllegalStateException("INSERT not confirmed"));
            }
        });
        for (Request peer : peers) {
            requests.add(() -> {
                try {
                    inserted.get(10, TimeUnit.SECONDS);
                    assertEquals(-1, failed.outcome);
                    peer.run();
                    assertEquals(-1, failed.outcome);
                    if (remaining.decrementAndGet() == 0) {
                        verify.run();
                        assertEquals(-1, failed.outcome);
                        release.complete(null);
                    }
                } catch (Exception | Error failure) {
                    release.completeExceptionally(failure);
                    throw failure;
                }
            });
        }
        held = failed;
        try {
            runBatch(requests.toArray(Request[]::new));
        } finally {
            held = null;
        }
    }

    private int transactionIndex(Advised proxy, Advisor[] advisors) throws Exception {
        assertFalse(proxy.isFrozen());
        int transaction = -1;
        int dispatch = -1;
        List<String> names = new ArrayList<>();
        for (int i = 0; i < advisors.length; i++) {
            var advice = advisors[i].getAdvice();
            String name = advice.getClass().getSimpleName();
            names.add(name);
            if (advice instanceof TransactionInterceptor interceptor) {
                assertEquals(-1, transaction, "Ambiguous transaction advice");
                transaction = i;
                var source = interceptor.getTransactionAttributeSource();
                assertNotNull(source);
                var save = CryptoOperationRepository.class.getMethod("save", Object.class);
                var attribute = source.getTransactionAttribute(save, proxy.getTargetClass());
                assertNotNull(attribute, "No transaction metadata for save");
                assertFalse(attribute.isReadOnly());
                assertTrue(attribute.rollbackOn(new InjectedFailure()));
            }
            if (name.equals("ImplementationMethodExecutionInterceptor")) {
                dispatch = i;
            }
        }
        System.out.println("Repository advisors: " + names);
        assertTrue(transaction >= 0 && transaction < dispatch,
            "Expected transaction advice before repository dispatch");
        return transaction;
    }

    private void runBatch(Request... requests) throws Exception {
        assertTrue(requests.length <= WORKERS);
        int capacity = dataSource.unwrap(HikariDataSource.class).getMaximumPoolSize();
        assertTrue(capacity >= requests.length, "Insufficient connections for concurrent requests");
        Advised proxy = (Advised) operationRepository;
        Advisor[] original = proxy.getAdvisors().clone();
        int index = transactionIndex(proxy, original) + 1;
        MethodInterceptor observer = this::observe;
        List<Callable<Void>> tasks = Arrays.stream(requests).<Callable<Void>>map(request -> () -> {
            request.run();
            return null;
        }).toList();

        proxy.addAdvice(index, observer);
        try {
            assertSame(observer, proxy.getAdvisors()[index].getAdvice());
            workers = Executors.newFixedThreadPool(WORKERS);
            try {
                List<Future<Void>> results = workers.invokeAll(tasks, 30, TimeUnit.SECONDS);
                assertAll(results.stream().map(result -> () -> result.get()));
            } finally {
                workers.shutdownNow();
                assertTrue(workers.awaitTermination(15, TimeUnit.SECONDS));
            }
        } finally {
            assertTrue(proxy.removeAdvice(observer));
            Advisor[] restored = proxy.getAdvisors();
            assertEquals(original.length, restored.length);
            for (int i = 0; i < original.length; i++) {
                assertSame(original[i], restored[i], "Repository advisor changed at index " + i);
            }
        }
        System.out.printf("Rollback batch: fault index=%d, workers=%d, pool capacity=%d, advisors restored%n",
            index, requests.length, capacity);
    }

    private Object observe(MethodInvocation invocation) throws Throwable {
        String method = invocation.getMethod().getName();
        if (held != null && (method.equals(COUNTS) || method.equals(HISTORY))) {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            assertEquals(-1, held.outcome);
            assertNotEquals(held.connectionId, connectionId((Session) entityManager.getDelegate()));
            Object result = invocation.proceed();
            assertEquals(-1, held.outcome);
            independentReads.incrementAndGet();
            return result;
        }
        if (!method.equals("save")) {
            return invocation.proceed();
        }
        Attempt attempt = current.get();
        if (attempt == null) {
            return invocation.proceed();
        }
        assertNull(attempt.saved, "Repeated save in a single request");
        CryptoOperation operation = assertInstanceOf(CryptoOperation.class, invocation.getArguments()[0]);
        assertNull(operation.getId());
        assertEquals(attempt.owner, operation.getUserId());
        assertEquals(attempt.type, operation.getOperationType());

        TransactionStatus status = TransactionAspectSupport.currentTransactionStatus();
        Session session = (Session) entityManager.getDelegate();
        assertActive(status, session);
        attempt.connectionId = connectionId(session);
        if (held != null && held != attempt) {
            assertNotEquals(held.connectionId, attempt.connectionId);
            assertEquals(-1, held.outcome);
        }
        TransactionSynchronizationManager.registerSynchronization(attempt);

        Object result = invocation.proceed();
        assertActive(status, session);
        assertSame(operation, result);
        attempt.saved = row(operation);
        verifyInsert(session, attempt);
        if (attempt.fail) {
            attempt.afterInsert.run();
            assertActive(status, session);
            assertEquals(-1, attempt.outcome);
            assertEquals(attempt.connectionId, connectionId(session));
            attempt.injected = new InjectedFailure();
            throw attempt.injected;
        }
        return result;
    }

    private void assertActive(TransactionStatus status, Session session) {
        assertSame(status, TransactionAspectSupport.currentTransactionStatus());
        assertTrue(status.isNewTransaction());
        assertFalse(status.isCompleted());
        assertFalse(status.isRollbackOnly());
        assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
        assertTrue(TransactionSynchronizationManager.isSynchronizationActive());
        assertFalse(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
        assertSame(session, entityManager.getDelegate());
        assertTrue(session.isJoinedToTransaction());
    }

    private static long connectionId(Session session) {
        return session.doReturningWork(connection -> {
            assertFalse(connection.getAutoCommit());
            try (var statement = connection.createStatement();
                 var rs = statement.executeQuery("SELECT CONNECTION_ID()")) {
                assertTrue(rs.next());
                return rs.getLong(1);
            }
        });
    }

    // Bypass the first-level cache without changing the production flush boundary.
    private static void verifyInsert(Session session, Attempt attempt) {
        session.doWork(connection -> {
            assertFalse(connection.getAutoCommit());
            try (var statement = connection.prepareStatement("""
                    SELECT CONNECTION_ID(), @@in_transaction, user_id, operation_type
                    FROM crypto_operations WHERE id = ?
                    """)) {
                statement.setLong(1, attempt.saved.item().id());
                try (var rs = statement.executeQuery()) {
                    assertTrue(rs.next(), "INSERT missing on the transaction connection");
                    assertEquals(attempt.connectionId, rs.getLong(1));
                    assertTrue(rs.getBoolean(2));
                    assertEquals(attempt.owner, rs.getLong(3));
                    assertEquals(attempt.type.name(), rs.getString(4));
                    assertFalse(rs.next());
                }
            }
        });
    }

    private void assertCleanThread() {
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        assertFalse(TransactionSynchronizationManager.isSynchronizationActive());
        assertFalse(TransactionSynchronizationManager.hasResource(entityManager.getEntityManagerFactory()));
        assertFalse(TransactionSynchronizationManager.hasResource(dataSource));
        assertTrue(SecurityContextHolder.getContext().getAuthentication() == null,
            "Authentication remained on the worker");
    }

    private void write(Attempt attempt) throws Exception {
        assertCleanThread();
        MockHttpServletRequestBuilder request = cryptoRequest(attempt.type);
        assertTrue(current.get() == null, "Stale request observer");
        current.set(attempt);
        try {
            ResultActions response = perform(attempt.owner, request);
            attempt.assertCompleted();
            var result = response.andReturn();
            if (attempt.fail) {
                assertTrue(result.getResolvedException() == attempt.injected,
                    "Expected the exact injected persistence failure");
                response.andExpect(status().isInternalServerError());
                Map<?, ?> error = jsonMapper.readValue(
                    result.getResponse().getContentAsByteArray(), Map.class
                );
                assertTrue(Map.of(
                    "code", "CRYPTO_OPERATION_FAILED",
                    "message", "Unable to complete the cryptographic operation."
                ).equals(error), "Unexpected persistence error response");
            } else {
                response.andExpect(status().isOk());
                assertTrue(result.getResolvedException() == null);
            }
        } finally {
            current.remove();
        }
    }

    private ResultActions perform(long owner, MockHttpServletRequestBuilder request) throws Exception {
        String token = jwtTokenService.generateAccessToken(owner);
        ResultActions response = mockMvc.perform(request.header("Authorization", "Bearer " + token));
        assertCleanThread();
        return response.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(header().string("Cache-Control", "no-store"));
    }

    private <T> T read(long owner, String path, Class<T> type) throws Exception {
        byte[] body = perform(owner, get(path)).andExpect(status().isOk())
            .andReturn().getResponse().getContentAsByteArray();
        return jsonMapper.readValue(body, type);
    }

    private void assertQueries(long owner, Map<Long, Row> expected) throws Exception {
        List<OperationResponse> items = expected.values().stream()
            .filter(row -> Long.valueOf(owner).equals(row.owner()))
            .map(Row::item)
            .sorted(NEWEST_FIRST)
            .toList();
        long encryptions = items.stream().filter(item -> item.operationType() == ENCRYPT).count();
        assertEquals(new OperationStatisticsResponse(items.size(), encryptions, items.size() - encryptions),
            read(owner, API + "statistics", OperationStatisticsResponse.class));
        OperationHistoryResponse history = read(owner, API + "operations", OperationHistoryResponse.class);
        assertEquals(items.size(), history.totalElements());
        assertFalse(history.hasNext());
        assertEquals(items, history.operations());
    }

    private static Map<Long, Row> withCommitted(Map<Long, Row> baseline, Attempt... successes) {
        Map<Long, Row> expected = new HashMap<>(baseline);
        for (Attempt success : successes) {
            assertFalse(success.fail);
            success.assertCompleted();
            assertNull(expected.put(success.saved.item().id(), success.saved), "Operation ID reused");
        }
        return expected;
    }

    private void assertFinalState(Map<Long, Row> expected, Attempt failed) throws Exception {
        failed.assertCompleted();
        assertTrue(failed.fail);
        Map<Long, Row> actual = freshSnapshot();
        assertFalse(actual.containsKey(failed.saved.item().id()), "Rolled-back ID still present");
        assertEquals(expected, actual);
        for (long owner : userIds) {
            assertQueries(owner, expected);
        }
        System.out.printf("Rollback evidence: INSERT verified, STATUS_ROLLED_BACK, absent ID, "
                + "independent reads=%d, final owned rows=%d%n",
            independentReads.get(),
            actual.values().stream().filter(row -> userIds.contains(row.owner())).count());
    }

    // Use a new transaction for verification, never an outer transaction around the API.
    private Map<Long, Row> freshSnapshot() {
        assertFalse(TransactionSynchronizationManager.isActualTransactionActive());
        return new TransactionTemplate(transactionManager).execute(status -> {
            assertTrue(status.isNewTransaction());
            if (held != null) {
                assertEquals(-1, held.outcome);
                assertNotEquals(held.connectionId, connectionId((Session) entityManager.getDelegate()));
            }
            Map<Long, Row> rows = new HashMap<>();
            for (CryptoOperation operation : operationRepository.findAll()) {
                assertNull(rows.put(operation.getId(), row(operation)));
            }
            return rows;
        });
    }

    private long createUser(int encryptions, int decryptions) {
        String username = "rollback_" + UUID.randomUUID().toString().replace("-", "");
        User user = userRepository.saveAndFlush(new User(username, "disabled", fixtureTime));
        Long id = user.getId();
        assertTrue(userIds.add(id));
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (int i = 0; i < encryptions + decryptions; i++) {
                insert(id, i < encryptions ? ENCRYPT : DECRYPT, fixtureTime);
            }
        });
        return id;
    }

    private Row insert(long owner, OperationType type, LocalDateTime time) {
        return row(operationRepository.save(new CryptoOperation(owner, type, time)));
    }

    private static Row row(CryptoOperation operation) {
        assertNotNull(operation.getId());
        return new Row(operation.getUserId(), new OperationResponse(
            operation.getId(), operation.getOperationType(),
            operation.getCreatedAt().toInstant(ZoneOffset.UTC)
        ));
    }

    private MockHttpServletRequestBuilder cryptoRequest(OperationType type) throws Exception {
        byte[] key = bytes(AesGcmCipher.KEY_SIZE);
        byte[] message = bytes(32);
        byte[] aad = bytes(12);
        Object request = type == ENCRYPT
            ? new EncryptRequest(base64(key), base64(message), base64(aad))
            : new DecryptRequest(base64(key), base64(cipher.encrypt(key, message, aad)), base64(aad));
        return post(API + (type == ENCRYPT ? "encrypt" : "decrypt"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(jsonMapper.writeValueAsBytes(request));
    }

    private byte[] bytes(int length) {
        byte[] value = new byte[length];
        random.nextBytes(value);
        return value;
    }

    private static String base64(byte[] data) {
        return Base64.getEncoder().encodeToString(data);
    }
}
