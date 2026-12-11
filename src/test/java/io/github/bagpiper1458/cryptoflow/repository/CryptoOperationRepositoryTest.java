package io.github.bagpiper1458.cryptoflow.repository;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.ZoneOffset;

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
class CryptoOperationRepositoryTest {

    @Autowired
    private CryptoOperationRepository repository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        String databaseName = jdbcTemplate.queryForObject(
            "SELECT DATABASE()",
            String.class
        );

        // Prevent accidental deletion of development data.
        assertEquals("cryptoflow_test", databaseName);

        repository.deleteAllInBatch();
    }

    @Test
    void shouldApplyFlywayMigration() {
        Integer successfulMigrations = jdbcTemplate.queryForObject(
            """
            SELECT COUNT(*)
            FROM flyway_schema_history
            WHERE version = '1'
                AND success = 1
            """,
            Integer.class
        );

        assertEquals(1, successfulMigrations.intValue());
    }

    @Test
    void shouldSaveAndRetrieveOperation() {
        LocalDateTime createdAt = LocalDateTime.of(
            2026, 1, 1, 12, 30, 45, 123456000
        );

        CryptoOperation operation = new CryptoOperation(
            OperationType.ENCRYPT,
            createdAt
        );

        CryptoOperation saved = repository.saveAndFlush(operation);

        assertNotNull(saved.getId());

        CryptoOperation retrieved = repository.findById(saved.getId())
            .orElseThrow();

        assertEquals(saved.getId(), retrieved.getId());
        assertEquals(
            OperationType.ENCRYPT,
            retrieved.getOperationType()
        );
        assertEquals(createdAt, retrieved.getCreatedAt());
    }

    @Test
    void shouldCountOperationsByType() {
        LocalDateTime now = LocalDateTime.now(ZoneOffset.UTC);

        repository.saveAndFlush(
            new CryptoOperation(OperationType.ENCRYPT, now)
        );

        repository.saveAndFlush(
            new CryptoOperation(OperationType.ENCRYPT, now)
        );

        repository.saveAndFlush(
            new CryptoOperation(OperationType.DECRYPT, now)
        );

        assertEquals(3L, repository.count());

        assertEquals(
            2L,
            repository.countByOperationType(OperationType.ENCRYPT)
        );

        assertEquals(
            1L,
            repository.countByOperationType(OperationType.DECRYPT)
        );
    }

    @Test
    void shouldDeleteOperation() {
        CryptoOperation saved = repository.saveAndFlush(
            new CryptoOperation(
                OperationType.DECRYPT,
                LocalDateTime.now(ZoneOffset.UTC)
            )
        );

        Long id = saved.getId();

        repository.deleteById(id);

        assertFalse(repository.existsById(id));
        assertEquals(0L, repository.count());
    }

    @Test
    void shouldRollbackTransaction() {
        TransactionTemplate transactionTemplate =
            new TransactionTemplate(transactionManager);

        transactionTemplate.executeWithoutResult(status -> {
            repository.saveAndFlush(
                new CryptoOperation(
                    OperationType.ENCRYPT,
                    LocalDateTime.now(ZoneOffset.UTC)
                )
            );

            assertEquals(1L, repository.count());

            status.setRollbackOnly();
        });

        assertEquals(0L, repository.count());
    }

    @Test
    void shouldRejectInvalidOperationType() {
        assertThrows(
            DataIntegrityViolationException.class,
            () -> jdbcTemplate.update(
                """
                INSERT INTO crypto_operations (
                    operation_type,
                    created_at
                )
                VALUES ('INVALID', UTC_TIMESTAMP(6))
                """
            )
        );

        assertEquals(0L, repository.count());
    }
}