package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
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
class UserRegistrationConcurrencyIntegrationTest {

    private static final int TIMEOUT_SECONDS = 30;

    private final String username =
        "reg" + UUID.randomUUID().toString().replace("-", "");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JsonMapper jsonMapper;

    private ExecutorService workers;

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
        jdbcTemplate.update(
            "DELETE FROM users WHERE LOWER(username) LIKE ?", username + "%"
        );
    }

    @Test
    void shouldCreateOnlyOneUserForConcurrentRegistrations() throws Exception {
        List<Registration> results = registerConcurrently(
            username, username, username, username
        );

        assertSingleWinner(results, 3);
    }

    @Test
    void shouldRejectConcurrentCaseInsensitiveDuplicates() throws Exception {
        List<Registration> results = registerConcurrently(
            username, username.toUpperCase(Locale.ROOT),
            "Reg" + username.substring(3), "rEg" + username.substring(3)
        );

        assertSingleWinner(results, 3);
    }

    @Test
    void shouldRegisterDifferentUsersConcurrently() throws Exception {
        List<Registration> results = registerConcurrently(
            username + "a", username + "b", username + "c", username + "d"
        );

        assertEquals(4, results.size());
        for (Registration result : results) {
            assertEquals(201, result.status());
            assertOneCommittedUser(result.request().username());
        }
    }

    @Test
    void shouldPreserveWinningRegistrationCredentials() throws Exception {
        List<Registration> results = registerConcurrently(username, username);
        User saved = assertSingleWinner(results, 1);

        for (Registration result : results) {
            boolean matches = passwordEncoder.matches(
                result.request().password(), saved.getPasswordHash()
            );
            assertEquals(result.status() == 201, matches);
        }
    }

    @Test
    void shouldHandleDuplicateRegistrationAfterConcurrentExistenceChecks()
            throws Exception {

        CyclicBarrier bothAbsent = new CyclicBarrier(2);
        AtomicInteger negativeChecks = new AtomicInteger();
        AtomicInteger inserts = new AtomicInteger();
        AtomicInteger duplicateKeys = new AtomicInteger();

        // Observe the real proxy chain, including transaction and exception advice.
        MethodInterceptor race = invocation -> {
            String method = invocation.getMethod().getName();
            Object[] args = invocation.getArguments();
            if (method.equals("existsByUsername") && username.equals(args[0])) {
                Object exists = invocation.proceed();
                if (Boolean.FALSE.equals(exists)) {
                    negativeChecks.incrementAndGet();
                    bothAbsent.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                }
                return exists;
            }
            if (method.equals("saveAndFlush") && args[0] instanceof User user
                    && username.equals(user.getUsername())) {
                inserts.incrementAndGet();
                try {
                    return invocation.proceed();
                } catch (DataIntegrityViolationException exception) {
                    if (exception.getMostSpecificCause() instanceof SQLException sql
                            && sql.getErrorCode() == 1062) {
                        duplicateKeys.incrementAndGet();
                    }
                    throw exception;
                }
            }
            return invocation.proceed();
        };

        Advised proxy = (Advised) userRepository;
        proxy.addAdvice(0, race);
        try {
            List<Registration> results = registerConcurrently(username, username);
            assertSingleWinner(results, 1);
            assertEquals(2, negativeChecks.get());
            assertEquals(2, inserts.get());
            assertEquals(1, duplicateKeys.get());
        } finally {
            proxy.removeAdvice(race);
        }
    }

    private List<Registration> registerConcurrently(String... names)
            throws InterruptedException {

        workers = Executors.newFixedThreadPool(names.length);
        CyclicBarrier start = new CyclicBarrier(names.length);
        List<Future<Registration>> futures = new ArrayList<>();
        try {
            for (String name : names) {
                RegisterRequest request = new RegisterRequest(
                    name, UUID.randomUUID().toString()
                );
                Callable<Registration> task = () -> {
                    start.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                    return register(request);
                };
                futures.add(workers.submit(task));
            }

            List<Registration> results = new ArrayList<>();
            assertAll(futures.stream().map(future -> () ->
                results.add(future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            ));
            return results;
        } finally {
            workers.shutdownNow();
            assertTrue(workers.awaitTermination(TIMEOUT_SECONDS, TimeUnit.SECONDS),
                "Registration workers did not terminate");
        }
    }

    private Registration register(RegisterRequest request) throws Exception {
        ResultActions response = mockMvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsBytes(request))
        );
        int status = response.andReturn().getResponse().getStatus();
        if (status == 201) {
            response.andExpect(jsonPath("$.username")
                .value(request.username().toLowerCase(Locale.ROOT)));
        } else {
            response.andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("USERNAME_ALREADY_EXISTS"));
        }
        return new Registration(request, status);
    }

    private User assertSingleWinner(List<Registration> results, int conflicts) {
        assertEquals(1, results.stream().filter(r -> r.status() == 201).count());
        assertEquals(conflicts, results.stream().filter(r -> r.status() == 409).count());
        return assertOneCommittedUser(username);
    }

    private User assertOneCommittedUser(String name) {
        assertEquals(1L, jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM users WHERE LOWER(username) = ?",
            Long.class, name
        ));
        User saved = userRepository.findByUsername(name).orElseThrow();
        assertEquals(name, saved.getUsername());
        return saved;
    }

    private record Registration(RegisterRequest request, int status) {}
}
