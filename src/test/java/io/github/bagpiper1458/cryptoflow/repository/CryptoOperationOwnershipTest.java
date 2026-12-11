package io.github.bagpiper1458.cryptoflow.repository;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.entity.User;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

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
@Transactional
class CryptoOperationOwnershipTest {

    private static final String TEST_PASSWORD_HASH =
        "test-password-hash-placeholder";

    @Autowired
    private CryptoOperationRepository operationRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void setUp() {

        assertEquals(
            "cryptoflow_test",
            jdbcTemplate.queryForObject(
                "SELECT DATABASE()", String.class
            )
        );
    }

    @Test
    void shouldApplyOwnershipMigration() {

        Integer successfulMigrations =
            jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM flyway_schema_history
                WHERE version = '3'
                    AND success = 1
                """,
                Integer.class
            );

        assertEquals(
            1,
            successfulMigrations.intValue()
        );
    }

    @Test
    void shouldPreserveAnonymousOperations() {

        CryptoOperation operation =
            operationRepository.saveAndFlush(
                new CryptoOperation(
                    OperationType.ENCRYPT,
                    now()
                )
            );

        Long operationId = operation.getId();

        entityManager.clear();

        CryptoOperation retrieved =
            operationRepository.findById(operationId)
                .orElseThrow();

        assertNull(retrieved.getUserId());

        assertEquals(
            OperationType.ENCRYPT,
            retrieved.getOperationType()
        );
    }

    @Test
    void shouldPersistOperationOwnership() {

        User user = createUser();

        CryptoOperation operation = saveOperation(
            user,
            OperationType.ENCRYPT,
            now()
        );

        Long operationId = operation.getId();

        entityManager.clear();

        CryptoOperation retrieved =
            operationRepository.findById(operationId)
                .orElseThrow();

        assertEquals(
            user.getId(),
            retrieved.getUserId()
        );

        assertEquals(
            OperationType.ENCRYPT,
            retrieved.getOperationType()
        );
    }

    @Test
    void shouldReturnPaginatedUserOperationsOnly() {

        User alice = createUser();
        User bob = createUser();

        LocalDateTime timestamp = now();

        CryptoOperation oldest = saveOperation(
            alice,
            OperationType.ENCRYPT,
            timestamp.minusSeconds(10)
        );

        CryptoOperation middle = saveOperation(
            alice,
            OperationType.DECRYPT,
            timestamp
        );

        CryptoOperation newest = saveOperation(
            alice,
            OperationType.ENCRYPT,
            timestamp
        );

        saveOperation(
            bob,
            OperationType.DECRYPT,
            timestamp.plusSeconds(10)
        );

        operationRepository.saveAndFlush(
            new CryptoOperation(
                OperationType.ENCRYPT,
                timestamp.plusSeconds(20)
            )
        );

        Page<CryptoOperation> firstPage =
            operationRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(
                    alice.getId(),
                    PageRequest.of(0, 2)
                );

        assertEquals(3L, firstPage.getTotalElements());
        assertEquals(2, firstPage.getTotalPages());
        assertEquals(2, firstPage.getNumberOfElements());
        assertTrue(firstPage.hasNext());

        assertEquals(
            List.of(newest.getId(), middle.getId()),
            firstPage.getContent()
                .stream()
                .map(CryptoOperation::getId)
                .toList()
        );

        assertTrue(
            firstPage.getContent()
                .stream()
                .allMatch(operation ->
                    alice.getId().equals(operation.getUserId())
                )
        );

        Page<CryptoOperation> secondPage =
            operationRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(
                    alice.getId(),
                    PageRequest.of(1, 2)
                );

        assertEquals(1, secondPage.getNumberOfElements());
        assertFalse(secondPage.hasNext());

        assertEquals(
            oldest.getId(),
            secondPage.getContent().getFirst().getId()
        );

        Page<CryptoOperation> emptyPage =
            operationRepository
                .findByUserIdOrderByCreatedAtDescIdDesc(
                    alice.getId(),
                    PageRequest.of(2, 2)
                );

        assertTrue(emptyPage.isEmpty());
        assertEquals(3L, emptyPage.getTotalElements());
    }

    @Test
    void shouldCountOperationsByUserAndType() {

        User alice = createUser();
        User bob = createUser();
        User charlie = createUser();

        LocalDateTime timestamp = now();

        saveOperation(
            alice, OperationType.ENCRYPT, timestamp
        );

        saveOperation(
            alice, OperationType.ENCRYPT, timestamp
        );

        saveOperation(
            alice, OperationType.DECRYPT, timestamp
        );

        saveOperation(
            bob, OperationType.DECRYPT, timestamp
        );

        operationRepository.saveAndFlush(
            new CryptoOperation(
                OperationType.ENCRYPT,
                timestamp
            )
        );

        assertEquals(
            3L,
            operationRepository.countByUserId(
                alice.getId()
            )
        );

        assertEquals(
            2L,
            operationRepository
                .countByUserIdAndOperationType(
                    alice.getId(),
                    OperationType.ENCRYPT
                )
        );

        assertEquals(
            1L,
            operationRepository
                .countByUserIdAndOperationType(
                    alice.getId(),
                    OperationType.DECRYPT
                )
        );

        assertEquals(
            1L,
            operationRepository.countByUserId(
                bob.getId()
            )
        );

        assertEquals(
            0L,
            operationRepository
                .countByUserIdAndOperationType(
                    bob.getId(),
                    OperationType.ENCRYPT
                )
        );

        assertEquals(
            0L,
            operationRepository.countByUserId(
                charlie.getId()
            )
        );
    }

    @Test
    void shouldRejectNonexistentUserId() {

        assertFalse(
            userRepository.existsById(-1L)
        );

        assertThrows(
            DataIntegrityViolationException.class,
            () -> jdbcTemplate.update(
                """
                INSERT INTO crypto_operations (
                    user_id,
                    operation_type,
                    created_at
                )
                VALUES (?, 'ENCRYPT', UTC_TIMESTAMP(6))
                """,
                -1L
            )
        );
    }

    private User createUser() {

        String username = "history_" +
            UUID.randomUUID().toString()
                .replace("-", "");

        return userRepository.saveAndFlush(
            new User(
                username,
                TEST_PASSWORD_HASH,
                now()
            )
        );
    }

    private CryptoOperation saveOperation(
            User user,
            OperationType operationType,
            LocalDateTime createdAt) {

        return operationRepository.saveAndFlush(
            new CryptoOperation(
                user.getId(),
                operationType,
                createdAt
            )
        );
    }

    private LocalDateTime now() {

        return LocalDateTime.now(ZoneOffset.UTC)
            .truncatedTo(ChronoUnit.MICROS);
    }
}