package io.github.bagpiper1458.cryptoflow.repository;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.entity.User;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.NONE,
    properties = {
        "spring.autoconfigure.exclude=",
        "spring.flyway.enabled=true",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.jpa.open-in-view=false",
        "spring.sql.init.mode=never"
    }
)
@Import(MariaDbTestConfiguration.class)
class UserRepositoryTest {

    // Persistence test fixture, not a real password hash.
    private static final String TEST_PASSWORD_HASH =
        "test-password-hash-placeholder";

    @Autowired
    private UserRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        assertEquals(
            "cryptoflow_test",
            jdbcTemplate.queryForObject(
                "SELECT DATABASE()", String.class
            )
        );

        repository.deleteAllInBatch();
    }

    @Test
    void shouldApplyUserMigration() {
        Integer successfulMigrations = jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM flyway_schema_history
            WHERE version = '2'
                AND success = 1
            """,
            Integer.class
        );

        assertEquals(1, successfulMigrations.intValue());
    }

    @Test
    void shouldSaveAndRetrieveUser() {
        LocalDateTime createdAt = LocalDateTime
            .now(ZoneOffset.UTC)
            .truncatedTo(ChronoUnit.MICROS);

        User user = new User(
            "alice",
            TEST_PASSWORD_HASH,
            createdAt
        );

        User saved = repository.saveAndFlush(user);

        assertNotNull(saved.getId());

        User retrieved = repository
            .findByUsername("alice")
            .orElseThrow();

        assertEquals(saved.getId(), retrieved.getId());
        assertEquals("alice", retrieved.getUsername());

        assertEquals(
            TEST_PASSWORD_HASH,
            retrieved.getPasswordHash()
        );

        assertEquals(createdAt, retrieved.getCreatedAt());
    }

    @Test
    void shouldCheckUsernameExistence() {
        repository.saveAndFlush(
            new User(
                "alice",
                TEST_PASSWORD_HASH,
                LocalDateTime.now(ZoneOffset.UTC)
            )
        );

        assertTrue(repository.existsByUsername("alice"));
        assertFalse(repository.existsByUsername("bob"));
        assertTrue(repository.findByUsername("bob").isEmpty());
    }

    @Test
    void shouldRejectDuplicateUsername() {
        repository.saveAndFlush(
            new User(
                "alice",
                TEST_PASSWORD_HASH,
                LocalDateTime.now(ZoneOffset.UTC)
            )
        );

        assertThrows(
            DataIntegrityViolationException.class,
            () -> repository.saveAndFlush(
                new User(
                    "alice",
                    TEST_PASSWORD_HASH,
                    LocalDateTime.now(ZoneOffset.UTC)
                )
            )
        );

        assertEquals(1L, repository.count());
    }
}