package io.github.bagpiper1458.cryptoflow.controller;

import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import jakarta.persistence.EntityManagerFactory;
import org.aopalliance.intercept.MethodInterceptor;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.stubbing.Answer;
import org.springframework.aop.framework.Advised;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.TestExecutionListeners;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.support.AbstractTestExecutionListener;
import org.springframework.test.context.support.DirtiesContextTestExecutionListener;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import tools.jackson.databind.json.JsonMapper;

import java.sql.SQLTransientConnectionException;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static java.util.concurrent.TimeUnit.MILLISECONDS;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.transaction.support.TransactionSynchronizationManager.*;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never",
    "spring.datasource.hikari.maximum-pool-size=2",
    "spring.datasource.hikari.minimum-idle=2",
    "spring.datasource.hikari.connection-timeout=1000",
    "cryptoflow.resources.authentication.max-concurrent-password-operations=1"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import(MariaDbTestConfiguration.class)
@DirtiesContext
@TestExecutionListeners(listeners = DatabaseResourceLifecycleIntegrationTest.ClosedPoolCheck.class,
    mergeMode = TestExecutionListeners.MergeMode.MERGE_WITH_DEFAULTS)
class DatabaseResourceLifecycleIntegrationTest {

    // After-class listeners run in reverse order. Observe Spring's teardown without closing a cached bean.
    static class ClosedPoolCheck extends AbstractTestExecutionListener {
        @Override
        public int getOrder() {
            return new DirtiesContextTestExecutionListener().getOrder() - 1;
        }

        @Override
        public void beforeTestClass(TestContext context) {
            context.setAttribute(getClass().getName(), context.getApplicationContext().getBean(HikariDataSource.class));
        }

        @Override
        public void afterTestClass(TestContext context) {
            var source = (HikariDataSource) context.removeAttribute(getClass().getName());
            assertTrue(source.isClosed(), "Spring did not close the dedicated pool");
        }
    }

    @Autowired private HikariDataSource source;
    @Autowired private EntityManagerFactory emf;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MockMvc mvc;
    @Autowired private JsonMapper mapper;
    @Autowired private UserRepository users;
    @MockitoSpyBean private PasswordEncoder encoder;

    private final String owner = "pool" + UUID.randomUUID().toString().replace("-", "");
    private final String input = UUID.randomUUID().toString();
    private HikariPoolMXBean pool;
    private ExecutorService worker;

    @BeforeEach
    void prepareAccount() throws Exception {
        assertDatabase();
        assertEquals(2, source.getMaximumPoolSize());
        assertEquals(1000, source.getConnectionTimeout());
        pool = source.getHikariPoolMXBean();
        register(owner);
        assertQuiescent();
        worker = Executors.newSingleThreadExecutor();
    }

    private void assertDatabase() {
        assertEquals("cryptoflow_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
    }

    @AfterEach
    void cleanup() throws Exception {
        if (worker != null) {
            worker.shutdownNow();
            assertTrue(worker.awaitTermination(15, SECONDS));
        }
        assertDatabase();
        jdbc.update("DELETE FROM users WHERE username IN (?, ?)", owner, owner + "new");
        assertQuiescent();
    }

    private void assertQuiescent() {
        assertUnbound();
        assertEquals(0, pool.getThreadsAwaitingConnection());
        assertEquals(0, pool.getActiveConnections());
    }

    private void assertUnbound() {
        assertFalse(isActualTransactionActive());
        assertFalse(isSynchronizationActive());
        assertFalse(hasResource(source));
        assertFalse(hasResource(emf));
    }

    @Test
    void registrationReleasesLookupResourcesBeforeEncoding() throws Exception {
        observePasswordWork(true);
    }

    @Test
    void loginReleasesLookupResourcesBeforeMatching() throws Exception {
        observePasswordWork(false);
    }

    private void observePasswordWork(boolean registration) throws Exception {
        var entered = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var calls = new AtomicInteger();
        Answer<Object> inspect = invocation -> {
            calls.incrementAndGet();
            assertQuiescent();
            entered.countDown();
            assertTrue(resume.await(20, SECONDS));
            Object result = invocation.callRealMethod();
            assertQuiescent();
            return result;
        };
        if (registration) {
            doAnswer(inspect).when(encoder).encode(any());
        } else {
            doAnswer(inspect).when(encoder).matches(any(), anyString());
        }

        var request = worker.submit(() -> {
            if (registration) {
                register(owner + "new");
            } else {
                login();
            }
            assertQuiescent();
            return null;
        });
        try {
            assertTrue(entered.await(10, SECONDS));
            assertQuiescent();
            assertFalse(request.isDone());
        } finally {
            resume.countDown();
        }
        request.get(15, SECONDS);
        assertEquals(1, calls.get());
        assertQuiescent();
    }

    @Test
    void loginUsesTheOnlyPermitWhileRegistrationIsInsideTheWriteTransaction() throws Exception {
        var entered = new CountDownLatch(1);
        var resume = new CountDownLatch(1);
        var proxy = (Advised) users;
        var advisors = proxy.getAdvisors();
        int transaction = IntStream.range(0, advisors.length)
            .filter(i -> advisors[i].getAdvice() instanceof TransactionInterceptor)
            .findFirst().orElseThrow();

        MethodInterceptor holdWrite = invocation -> {
            if (invocation.getMethod().getName().equals("saveAndFlush")
                    && invocation.getArguments()[0] instanceof User user
                    && user.getUsername().equals(owner + "new")) {
                assertTrue(isActualTransactionActive());
                assertTrue(hasResource(emf));
                assertTrue(hasResource(source));
                entered.countDown();
                assertTrue(resume.await(20, SECONDS));
            }
            return invocation.proceed();
        };
        proxy.addAdvice(transaction + 1, holdWrite);
        try {
            var writing = worker.submit(() -> {
                register(owner + "new");
                assertUnbound();
                return null;
            });
            try {
                assertTrue(entered.await(10, SECONDS));
                assertEquals(1, pool.getActiveConnections());
                login();
                assertEquals(1, pool.getActiveConnections());
                assertFalse(writing.isDone());
            } finally {
                resume.countDown();
            }
            writing.get(15, SECONDS);
        } finally {
            assertTrue(proxy.removeAdvice(holdWrite));
        }
        assertTrue(users.existsByUsername(owner + "new"));
        assertQuiescent();
    }

    @Test
    void exhaustedPoolTimesOutSafelyAndRecoversAfterBothLoansAreReturned() throws Exception {
        try (var first = source.getConnection(); var second = source.getConnection()) {
            assertFalse(first.isClosed() || second.isClosed());
            assertEquals(2, pool.getActiveConnections());
            assertEquals(0, pool.getIdleConnections());

            var acquisition = worker.submit(() -> {
                long start = System.nanoTime();
                assertThrows(SQLTransientConnectionException.class, () -> {
                    try (var unexpected = source.getConnection()) {
                        fail("The pool admitted a third connection");
                    }
                });
                return System.nanoTime() - start;
            });
            long elapsed = acquisition.get(5, SECONDS);
            assertTrue(elapsed >= MILLISECONDS.toNanos(source.getConnectionTimeout() - 10));
            assertEquals(0, pool.getThreadsAwaitingConnection());

            var rejected = worker.submit(() -> {
                var response = performLogin();
                assertEquals(500, response.getStatus());
                assertEquals("no-store", response.getHeader("Cache-Control"));
                var body = mapper.readTree(response.getContentAsByteArray());
                assertEquals(2, body.size());
                assertTrue("AUTH_OPERATION_FAILED".equals(body.path("code").asString("")));
                assertTrue("Unable to complete the authentication operation."
                    .equals(body.path("message").asString("")));
                assertUnbound();
                return null;
            });
            rejected.get(5, SECONDS);
            assertEquals(2, pool.getActiveConnections());
        }
        assertQuiescent();
        try (var connection = source.getConnection()) {
            assertTrue(connection.isValid(2));
            assertEquals(1, pool.getActiveConnections());
        }
        worker.submit(() -> {
            assertUnbound();
            login();
            assertQuiescent();
            return null;
        }).get(15, SECONDS);
        assertQuiescent();
    }

    private void register(String name) throws Exception {
        var response = mvc.perform(post("/api/v1/auth/register").contentType("application/json")
            .content(mapper.writeValueAsBytes(new RegisterRequest(name, input)))).andReturn().getResponse();
        assertEquals(201, response.getStatus());
    }

    private MockHttpServletResponse performLogin() throws Exception {
        return mvc.perform(post("/api/v1/auth/login").contentType("application/json")
            .content(mapper.writeValueAsBytes(new LoginRequest(owner, input)))).andReturn().getResponse();
    }

    private void login() throws Exception {
        var response = performLogin();
        assertEquals(200, response.getStatus());
        assertFalse(mapper.readTree(response.getContentAsByteArray()).path("accessToken").asString("").isBlank());
    }
}
