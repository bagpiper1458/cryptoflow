package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.crypto.gcm.AesGcmCipher;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationHistoryResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationStatisticsResponse;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import jakarta.persistence.EntityManager;
import org.aopalliance.intercept.MethodInterceptor;
import org.hibernate.Session;
import org.hibernate.SessionEventListener;
import org.hibernate.cfg.AvailableSettings;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.security.SecureRandom;
import java.sql.Connection;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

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
@Import({MariaDbTestConfiguration.class, UserQueryConcurrencyIntegrationTest.ObservationConfiguration.class})
class UserQueryConcurrencyIntegrationTest {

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

    private final SecureRandom random = new SecureRandom();
    private final Set<Long> userIds = new HashSet<>();
    private final LocalDateTime fixtureTime = LocalDateTime.now(ZoneOffset.UTC).minusDays(1);
    private final ThreadLocal<Workload> activeWork = new ThreadLocal<>();
    private ExecutorService workers;

    private record Row(Long owner, OperationResponse item) {}
    private record Counts(long encryptions, long decryptions) {
        long total() {
            return encryptions + decryptions;
        }

        OperationStatisticsResponse statistics() {
            return new OperationStatisticsResponse(total(), encryptions, decryptions);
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
    void shouldReturnCorrectStatisticsDuringConcurrentWrites() throws Exception {
        exerciseConcurrentReads(false);
    }

    @Test
    void shouldPreserveHistoryIntegrityDuringConcurrentWrites() throws Exception {
        exerciseConcurrentReads(true);
    }

    @Test
    void shouldVerifyStatisticsSnapshotConsistency() throws Exception {
        long owner = createUser(4, 2);
        Snapshot snapshot = new Snapshot(owner);
        snapshot.run(COUNTS, () -> {
            OperationStatisticsResponse response = statistics(owner);
            assertEquals(List.of(ENCRYPT, DECRYPT), snapshot.countOrder);
            Counts expected = new Counts(4, snapshot.repeatableRead() ? 2 : 3);
            assertEquals(expected.statistics(), response);
            System.out.printf("Statistics snapshot %s: ENCRYPT=%d DECRYPT=%d%n",
                snapshot.reader.isolation(), response.encryptionCount(), response.decryptionCount());
        });
        assertEquals(new Counts(5, 3).statistics(), statistics(owner));
    }

    @Test
    void shouldVerifyHistoryContentAndCountConsistency() throws Exception {
        long owner = createUser(7, 5);
        List<OperationResponse> initial = owned(snapshot(), owner);
        Snapshot snapshot = new Snapshot(owner);
        snapshot.run(HISTORY, () -> {
            OperationHistoryResponse response = history(owner, 0, 5);
            assertEquals(initial.subList(0, 5), response.operations());
            assertPage(response, 0, 5, snapshot.repeatableRead() ? 12 : 14);
            assertEquals(List.of("content start", "content end", "writer committed",
                "count start", "count end"), snapshot.events);
            System.out.printf("History snapshot %s: %s total=%d%n",
                snapshot.reader.isolation(), snapshot.events, response.totalElements());
        });
        List<OperationResponse> committed = owned(snapshot(), owner);
        assertEquals(14, committed.size());
        assertTraversal(owner, committed, 5);
    }

    @Test
    void shouldPreserveStableOrderingAndExplainPaginationDrift() throws Exception {
        long owner = createUser(4, 3);
        List<OperationResponse> original = owned(snapshot(), owner);
        assertEquals(7, original.size());
        assertEquals(1, original.stream().map(OperationResponse::createdAt).distinct().count());
        assertTraversal(owner, original, 3);

        OperationHistoryResponse first = history(owner, 0, 3);
        assertPage(first, 0, 3, 7);
        assertEquals(original.subList(0, 3), first.operations());
        Row newer = insert(owner, ENCRYPT, fixtureTime.plusSeconds(1));
        OperationHistoryResponse second = history(owner, 1, 3);
        assertPage(second, 1, 3, 8);
        // A new leading row shifts the offset. Only the boundary row repeats across requests.
        assertEquals(original.subList(2, 5), second.operations());
        assertEquals(first.operations().getLast(), second.operations().getFirst());
        List<OperationResponse> updated = new ArrayList<>(original);
        updated.addFirst(newer.item());
        assertEquals(updated, owned(snapshot(), owner));
        assertTraversal(owner, updated, 3);
    }

    // One reader and one writer per owner. Only the writer appends to saved, only the
    // reader appends to pages. The test thread inspects both after joining all workers.
    private record Workload(long owner, Counts initial, List<OperationType> writes,
                            CyclicBarrier pair, List<Row> saved, List<OperationHistoryResponse> pages) {
        Counts after(int completed) {
            long encryptions = writes.subList(0, completed).stream().filter(ENCRYPT::equals).count();
            return new Counts(initial.encryptions() + encryptions,
                initial.decryptions() + completed - encryptions);
        }
    }

    private Workload workload(int encryptions, int decryptions, OperationType... writes) {
        return new Workload(createUser(encryptions, decryptions), new Counts(encryptions, decryptions),
            List.of(writes), new CyclicBarrier(2), new ArrayList<>(), new ArrayList<>());
    }

    private Callable<Void> forUser(Workload work, Request request) {
        return () -> {
            activeWork.set(work);
            try {
                request.run();
                return null;
            } finally {
                activeWork.remove();
            }
        };
    }

    private void exerciseConcurrentReads(boolean readHistory) throws Exception {
        List<Workload> users = List.of(
            workload(8, 1, ENCRYPT, DECRYPT, ENCRYPT, ENCRYPT),
            workload(1, 9, DECRYPT, ENCRYPT, DECRYPT, DECRYPT),
            workload(4, 4, ENCRYPT, ENCRYPT, DECRYPT)
        );
        Map<Long, Row> before = snapshot();
        List<Callable<Void>> tasks = new ArrayList<>();
        for (Workload work : users) {
            tasks.add(forUser(work, () -> {
                for (int i = 0; i < work.writes().size(); i++) {
                    if (readHistory) {
                        work.pages().add(history(work.owner(), i % 3, 3));
                    } else {
                        OperationStatisticsResponse stats = statistics(work.owner());
                        assertTrue(stats.encryptionCount() >= 0 && stats.decryptionCount() >= 0);
                        assertEquals(stats.encryptionCount() + stats.decryptionCount(),
                            stats.totalOperations());
                        assertTrue(stats.equals(work.after(i).statistics())
                            || stats.equals(work.after(i + 1).statistics()),
                            "Counts outside this user's current write interval");
                    }
                }
            }));
            tasks.add(forUser(work, () -> {
                for (OperationType type : work.writes()) {
                    write(work.owner(), type);
                }
            }));
        }

        // Rendezvous inside both live requests, once per round. The previous save has
        // committed and the next save cannot proceed until the reader starts its next round.
        MethodInterceptor overlap = invocation -> {
            if (activeWork.get() == null) {
                return invocation.proceed();
            }
            String method = invocation.getMethod().getName();
            Object[] args = invocation.getArguments();
            if (method.equals("save") && args[0] instanceof CryptoOperation operation) {
                Workload work = activeWork.get();
                assertEquals(work.owner(), operation.getUserId());
                work.pair().await(10, TimeUnit.SECONDS);
                CryptoOperation saved = (CryptoOperation) invocation.proceed();
                work.saved().add(row(saved));
                return saved;
            }
            if (readHistory ? method.equals(HISTORY) : (method.equals(COUNTS) && args[1] == ENCRYPT)) {
                Workload work = activeWork.get();
                assertEquals(work.owner(), args[0]);
                work.pair().await(10, TimeUnit.SECONDS);
            }
            return invocation.proceed();
        };
        runObserved(overlap, tasks);

        Map<Long, Row> committed = snapshot();
        Map<Long, Row> expected = new HashMap<>(before);
        for (Workload work : users) {
            assertEquals(work.writes().size(), work.saved().size());
            for (int i = 0; i < work.saved().size(); i++) {
                Row saved = work.saved().get(i);
                assertEquals(work.owner(), saved.owner());
                assertEquals(work.writes().get(i), saved.item().operationType());
                assertNull(expected.put(saved.item().id(), saved), "Duplicate operation ID");
            }
        }
        assertEquals(expected, committed, "Unexpected, missing or changed operations");
        for (Workload work : users) {
            List<OperationResponse> records = owned(committed, work.owner());
            Counts counts = work.after(work.writes().size());
            assertEquals(counts.total(), records.size());
            assertEquals(counts.encryptions(),
                records.stream().filter(item -> item.operationType() == ENCRYPT).count());
            assertEquals(counts.statistics(), statistics(work.owner()));
            if (readHistory) {
                assertConcurrentPages(work, owned(before, work.owner()));
                assertTraversal(work.owner(), records, 3);
            }
        }
    }

    private void assertConcurrentPages(Workload work, List<OperationResponse> initial) {
        assertEquals(work.writes().size(), work.pages().size());
        for (int i = 0; i < work.pages().size(); i++) {
            OperationHistoryResponse response = work.pages().get(i);
            int page = i % 3;
            int visible = Math.toIntExact(response.totalElements() - initial.size());
            assertTrue(visible == i || visible == i + 1, "Unexpected visible write count");
            List<OperationResponse> possible = new ArrayList<>(initial);
            work.saved().subList(0, visible).forEach(saved -> possible.add(saved.item()));
            possible.sort(NEWEST_FIRST);
            assertPage(response, page, 3, possible.size());
            assertEquals(possible.subList(page * 3, Math.min(page * 3 + 3, possible.size())),
                response.operations());
        }
    }

    private void assertTraversal(long owner, List<OperationResponse> expected, int size)
            throws Exception {
        List<OperationResponse> actual = new ArrayList<>();
        for (int page = 0; page * size < expected.size(); page++) {
            OperationHistoryResponse response = history(owner, page, size);
            assertPage(response, page, size, expected.size());
            actual.addAll(response.operations());
        }
        assertEquals(expected, actual);
        assertEquals(expected.size(), actual.stream().map(OperationResponse::id).distinct().count());
    }

    private static void assertPage(OperationHistoryResponse response, int page, int size, int total) {
        assertEquals(page, response.page());
        assertEquals(size, response.size());
        assertEquals(total, response.totalElements());
        assertEquals(Math.ceilDiv(total, size), response.totalPages());
        assertEquals((page + 1) * size < total, response.hasNext());
        List<OperationResponse> items = response.operations();
        assertEquals(Math.clamp(total - page * size, 0, size), items.size());
        assertEquals(items.size(), items.stream().map(OperationResponse::id).distinct().count());
        assertEquals(items.stream().sorted(NEWEST_FIRST).toList(), items);
    }

    private record ConnectionInfo(long id, String isolation) {}

    // Called at repository boundaries, never from a Hibernate SQL callback.
    private static ConnectionInfo connectionInfo(Session session) {
        return session.doReturningWork(connection -> {
            assertFalse(connection.getAutoCommit());
            int level = connection.getTransactionIsolation();
            try (var statement = connection.createStatement();
                 var rs = statement.executeQuery("SELECT CONNECTION_ID(), @@SESSION.transaction_isolation")) {
                assertTrue(rs.next());
                String isolation = rs.getString(2);
                int expected = switch (isolation) {
                    case "REPEATABLE-READ" -> Connection.TRANSACTION_REPEATABLE_READ;
                    case "READ-COMMITTED" -> Connection.TRANSACTION_READ_COMMITTED;
                    default -> throw new AssertionError("Unsupported isolation: " + isolation);
                };
                assertEquals(expected, level);
                return new ConnectionInfo(rs.getLong(1), isolation);
            }
        });
    }

    @FunctionalInterface
    private interface Request {
        void run() throws Exception;
    }

    private final class Snapshot {
        private final long owner;
        private final CompletableFuture<Void> firstRead = new CompletableFuture<>();
        private final CompletableFuture<Void> committed = new CompletableFuture<>();
        private final List<OperationType> countOrder = new ArrayList<>();
        private final List<String> events = new ArrayList<>();
        private final List<Row> inserted = new ArrayList<>();
        private Session session;
        private ConnectionInfo reader;

        Snapshot(long owner) {
            this.owner = owner;
        }

        boolean repeatableRead() {
            return reader.isolation().equals("REPEATABLE-READ");
        }

        void run(String method, Request request) throws Exception {
            Map<Long, Row> expected = snapshot();
            MethodInterceptor observe = invocation -> {
                if (!method.equals(invocation.getMethod().getName())) {
                    return invocation.proceed();
                }
                assertEquals(owner, invocation.getArguments()[0]);
                assertReaderTransaction();
                Object result;
                if (method.equals(COUNTS)) {
                    OperationType type = (OperationType) invocation.getArguments()[1];
                    result = invocation.proceed();
                    countOrder.add(type);
                    if (type == ENCRYPT) {
                        assertEquals(4L, result);
                        awaitCommit();
                    } else {
                        assertTrue(committed.isDone() && !committed.isCompletedExceptionally());
                        assertEquals(repeatableRead() ? 2L : 3L, result);
                    }
                } else {
                    HistoryTrace trace = new HistoryTrace(this);
                    session.addEventListeners(trace);
                    ACTIVE_TRACE.set(trace);
                    try {
                        result = invocation.proceed();
                    } finally {
                        ACTIVE_TRACE.remove();
                    }
                }
                assertReaderTransaction();
                return result;
            };

            runObserved(observe, List.of(
                () -> {
                    try {
                        request.run();
                        return null;
                    } finally {
                        firstRead.completeExceptionally(new IllegalStateException("Missing first read"));
                    }
                },
                () -> {
                    try {
                        firstRead.get(10, TimeUnit.SECONDS);
                        commitPair();
                        committed.complete(null);
                        return null;
                    } catch (Exception | Error failure) {
                        committed.completeExceptionally(failure);
                        throw failure;
                    }
                }
            ));
            assertEquals(2, inserted.size());
            assertEquals(List.of(ENCRYPT, DECRYPT),
                inserted.stream().map(row -> row.item().operationType()).toList());
            for (Row row : inserted) {
                assertEquals(owner, row.owner());
                assertNull(expected.put(row.item().id(), row));
            }
            assertEquals(expected, snapshot());
        }

        private void assertReaderTransaction() {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            Session current = (Session) entityManager.getDelegate();
            assertTrue(current.isJoinedToTransaction());
            ConnectionInfo info = connectionInfo(current);
            if (session == null) {
                session = current;
                reader = info;
            } else {
                assertSame(session, current);
                assertEquals(reader, info);
            }
        }

        private void awaitCommit() {
            assertTrue(firstRead.complete(null), "Repeated first read");
            try {
                committed.get(10, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError("Reader interrupted", interrupted);
            } catch (ExecutionException | TimeoutException failure) {
                throw new AssertionError("Writer did not commit", failure);
            }
        }

        private void commitPair() {
            AtomicBoolean afterCommit = new AtomicBoolean();
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                assertTrue(status.isNewTransaction());
                Session writer = (Session) entityManager.getDelegate();
                assertNotEquals(reader.id(), connectionInfo(writer).id());
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        afterCommit.set(true);
                    }
                });
                inserted.add(insert(owner, ENCRYPT, fixtureTime.plusSeconds(1)));
                inserted.add(insert(owner, DECRYPT, fixtureTime.plusSeconds(2)));
            });
            assertTrue(afterCommit.get(), "Writer transaction rolled back");
        }
    }

    // Only this test context installs the inspector. Only the selected repository call
    // on the reader thread activates it. The SQL is neither rewritten nor logged.
    private static final ThreadLocal<HistoryTrace> ACTIVE_TRACE = new ThreadLocal<>();

    @TestConfiguration(proxyBeanMethods = false)
    static class ObservationConfiguration {
        @Bean
        HibernatePropertiesCustomizer observeHistorySql() {
            StatementInspector inspector = sql -> {
                HistoryTrace trace = ACTIVE_TRACE.get();
                if (trace != null) {
                    trace.inspect(sql);
                }
                return sql;
            };
            return properties -> properties.put(AvailableSettings.STATEMENT_INSPECTOR, inspector);
        }
    }

    private final class HistoryTrace implements SessionEventListener {
        private final Snapshot snapshot;
        private final Object factory = entityManager.getEntityManagerFactory();
        private final Object holder = TransactionSynchronizationManager.getResource(factory);
        private String pending;
        private String executing;

        HistoryTrace(Snapshot snapshot) {
            this.snapshot = snapshot;
            assertNotNull(holder);
        }

        void inspect(String sql) {
            assertNull(pending);
            assertNull(executing);
            String normalized = sql.toLowerCase(Locale.ROOT);
            assertTrue(normalized.contains("crypto_operations") && normalized.contains("user_id"),
                "Unexpected SQL in the history repository call");
            if (normalized.contains("count(")) {
                // The content result has been consumed. Hold count preparation until commit.
                assertEquals(List.of("content start", "content end"), snapshot.events);
                snapshot.awaitCommit();
                snapshot.events.add("writer committed");
                pending = "count";
            } else {
                assertTrue(normalized.contains("order by") && normalized.contains("created_at"));
                pending = "content";
            }
        }

        private void checkTransaction() {
            assertTrue(TransactionSynchronizationManager.isActualTransactionActive());
            assertTrue(TransactionSynchronizationManager.isCurrentTransactionReadOnly());
            assertSame(holder, TransactionSynchronizationManager.getResource(factory));
        }

        @Override
        public void jdbcExecuteStatementStart() {
            if (ACTIVE_TRACE.get() == this) {
                checkTransaction();
                assertNotNull(pending, "JDBC execution without SQL classification");
                executing = pending;
                pending = null;
                snapshot.events.add(executing + " start");
            }
        }

        @Override
        public void jdbcExecuteStatementEnd() {
            if (ACTIVE_TRACE.get() == this) {
                checkTransaction();
                assertNotNull(executing);
                snapshot.events.add(executing + " end");
                executing = null;
            }
        }
    }

    private void runObserved(MethodInterceptor observer, List<Callable<Void>> tasks)
            throws InterruptedException {
        Advised proxy = (Advised) operationRepository;
        proxy.addAdvice(0, observer);
        try {
            workers = Executors.newFixedThreadPool(6);
            try {
                // One deadline for all tasks, including those still waiting for their peer.
                List<Future<Void>> results = workers.invokeAll(tasks, 30, TimeUnit.SECONDS);
                assertAll(results.stream().map(result -> () -> result.get()));
            } finally {
                workers.shutdownNow();
                assertTrue(workers.awaitTermination(15, TimeUnit.SECONDS));
            }
        } finally {
            proxy.removeAdvice(observer);
        }
    }

    private long createUser(int encryptions, int decryptions) {
        String username = "query_" + UUID.randomUUID().toString().replace("-", "");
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
            operation.getId(), operation.getOperationType(), operation.getCreatedAt().toInstant(ZoneOffset.UTC)
        ));
    }

    private Map<Long, Row> snapshot() {
        Map<Long, Row> rows = new HashMap<>();
        for (CryptoOperation operation : operationRepository.findAll()) {
            assertNull(rows.put(operation.getId(), row(operation)));
        }
        return rows;
    }

    private static List<OperationResponse> owned(Map<Long, Row> rows, long owner) {
        return rows.values().stream()
            .filter(row -> Long.valueOf(owner).equals(row.owner()))
            .map(Row::item)
            .sorted(NEWEST_FIRST)
            .toList();
    }

    private ResultActions perform(long owner, MockHttpServletRequestBuilder request) throws Exception {
        String token = jwtTokenService.generateAccessToken(owner);
        return mockMvc.perform(request.header("Authorization", "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
            .andExpect(header().string("Cache-Control", "no-store"));
    }

    private OperationHistoryResponse history(long owner, int page, int size) throws Exception {
        byte[] body = perform(owner, get(API + "operations")
                .param("page", String.valueOf(page)).param("size", String.valueOf(size)))
            .andReturn().getResponse().getContentAsByteArray();
        return jsonMapper.readValue(body, OperationHistoryResponse.class);
    }

    private OperationStatisticsResponse statistics(long owner) throws Exception {
        byte[] body = perform(owner, get(API + "statistics"))
            .andReturn().getResponse().getContentAsByteArray();
        return jsonMapper.readValue(body, OperationStatisticsResponse.class);
    }

    private void write(long owner, OperationType type) throws Exception {
        byte[] key = bytes(AesGcmCipher.KEY_SIZE);
        byte[] message = bytes(32);
        byte[] aad = bytes(12);
        Object request = type == ENCRYPT
            ? new EncryptRequest(base64(key), base64(message), base64(aad))
            : new DecryptRequest(base64(key), base64(cipher.encrypt(key, message, aad)), base64(aad));
        perform(owner, post(API + (type == ENCRYPT ? "encrypt" : "decrypt"))
            .contentType(MediaType.APPLICATION_JSON)
            .content(jsonMapper.writeValueAsBytes(request)));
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
