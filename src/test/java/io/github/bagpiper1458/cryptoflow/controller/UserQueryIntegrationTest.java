package io.github.bagpiper1458.cryptoflow.controller;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;

import static org.junit.jupiter.api.Assertions.*;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests for authenticated user queries,
 * pagination, and cross-user data isolation.
 */
@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc
@Import(MariaDbTestConfiguration.class)
class UserQueryIntegrationTest {

    private static final String PROFILE_URL =
        "/api/v1/users/me";

    private static final String HISTORY_URL =
        "/api/v1/crypto/operations";

    private static final String STATISTICS_URL =
        "/api/v1/crypto/statistics";

    private static final String KEY =
        "AAECAwQFBgcICQoLDA0ODw==";

    private static final String PLAINTEXT =
        "SGVsbG8sIENyeXB0b0Zsb3ch";

    private static final String TEST_PASSWORD_HASH =
        "test-password-hash-placeholder";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CryptoOperationRepository operationRepository;

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private User alice;
    private User bob;

    private String aliceToken;
    private String bobToken;

    private CryptoOperation aliceOldest;
    private CryptoOperation aliceMiddle;
    private CryptoOperation aliceNewest;
    private CryptoOperation bobOperation;

    private Long anonymousOperationId;

    private final List<Long> createdUserIds =
        new ArrayList<>();

    private boolean testDatabaseVerified;

    @BeforeEach
    void setUp() {

        assertTestDatabase();

        testDatabaseVerified = true;

        alice = createUser("alice");
        bob = createUser("bob");

        aliceToken = jwtTokenService.generateAccessToken(
            alice.getId()
        );

        bobToken = jwtTokenService.generateAccessToken(
            bob.getId()
        );

        LocalDateTime timestamp =
            LocalDateTime.now(ZoneOffset.UTC)
                .minusMinutes(1);

        aliceOldest = saveOperation(
            alice,
            OperationType.ENCRYPT,
            timestamp.minusSeconds(10)
        );

        aliceMiddle = saveOperation(
            alice,
            OperationType.DECRYPT,
            timestamp
        );

        aliceNewest = saveOperation(
            alice,
            OperationType.ENCRYPT,
            timestamp
        );

        bobOperation = saveOperation(
            bob,
            OperationType.DECRYPT,
            timestamp.plusSeconds(10)
        );

        CryptoOperation anonymousOperation =
            operationRepository.saveAndFlush(
                new CryptoOperation(
                    OperationType.ENCRYPT,
                    timestamp.plusSeconds(20)
                )
            );

        anonymousOperationId =
            anonymousOperation.getId();
    }

    @AfterEach
    void tearDown() {

        if (!testDatabaseVerified) {
            return;
        }

        assertTestDatabase();

        if (anonymousOperationId != null) {
            operationRepository.deleteById(
                anonymousOperationId
            );
        }

        for (Long userId : createdUserIds) {

            jdbcTemplate.update(
                """
                DELETE FROM crypto_operations
                WHERE user_id = ?
                """,
                userId
            );

            userRepository.deleteById(userId);
        }

        createdUserIds.clear();
    }

    @Test
    void shouldReturnAuthenticatedUserProfile()
            throws Exception {

        assertProfile(alice, aliceToken);
        assertProfile(bob, bobToken);
    }

    @Test
    void shouldReturnOnlyAuthenticatedUserOperations()
            throws Exception {

        getWithToken(HISTORY_URL, aliceToken)
            .andExpect(status().isOk())
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.operations", hasSize(3)))
            .andExpect(jsonPath("$.operations[0].id")
                .value(aliceNewest.getId()))
            .andExpect(jsonPath("$.operations[1].id")
                .value(aliceMiddle.getId()))
            .andExpect(jsonPath("$.operations[2].id")
                .value(aliceOldest.getId()))
            .andExpect(jsonPath("$.operations[0].operationType")
                .value("ENCRYPT"))
            .andExpect(jsonPath("$.operations[1].operationType")
                .value("DECRYPT"))
            .andExpect(jsonPath("$.operations[2].operationType")
                .value("ENCRYPT"))
            .andExpect(jsonPath("$.operations[0].createdAt")
                .isString())
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(20))
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.totalPages").value(1))
            .andExpect(jsonPath("$.hasNext").value(false));

        getWithToken(HISTORY_URL, bobToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations", hasSize(1)))
            .andExpect(jsonPath("$.operations[0].id")
                .value(bobOperation.getId()))
            .andExpect(jsonPath("$.operations[0].operationType")
                .value("DECRYPT"))
            .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void shouldReturnPaginatedOperationsInStableOrder()
            throws Exception {

        getWithToken(
            HISTORY_URL + "?page=0&size=2",
            aliceToken
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations", hasSize(2)))
            .andExpect(jsonPath("$.operations[0].id")
                .value(aliceNewest.getId()))
            .andExpect(jsonPath("$.operations[1].id")
                .value(aliceMiddle.getId()))
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(2))
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.hasNext").value(true));

        getWithToken(
            HISTORY_URL + "?page=1&size=2",
            aliceToken
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations", hasSize(1)))
            .andExpect(jsonPath("$.operations[0].id")
                .value(aliceOldest.getId()))
            .andExpect(jsonPath("$.page").value(1))
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.hasNext").value(false));

        getWithToken(
            HISTORY_URL + "?page=2&size=2",
            aliceToken
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations", hasSize(0)))
            .andExpect(jsonPath("$.page").value(2))
            .andExpect(jsonPath("$.totalElements").value(3))
            .andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void shouldReturnUserSpecificStatistics()
            throws Exception {

        assertStatistics(aliceToken, 3, 2, 1);
        assertStatistics(bobToken, 1, 0, 1);
    }

    @Test
    void shouldReturnEmptyHistoryAndZeroStatistics()
            throws Exception {

        User charlie = createUser("charlie");

        String charlieToken =
            jwtTokenService.generateAccessToken(
                charlie.getId()
            );

        getWithToken(HISTORY_URL, charlieToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations", hasSize(0)))
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(20))
            .andExpect(jsonPath("$.totalElements").value(0))
            .andExpect(jsonPath("$.totalPages").value(0))
            .andExpect(jsonPath("$.hasNext").value(false));

        assertStatistics(charlieToken, 0, 0, 0);
    }

    @Test
    void shouldIgnoreClientSuppliedUserId()
            throws Exception {

        String spoofedUserId =
            "?userId=" + bob.getId();

        getWithToken(
            PROFILE_URL + spoofedUserId,
            aliceToken
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id")
                .value(alice.getId()))
            .andExpect(jsonPath("$.username")
                .value(alice.getUsername()));

        getWithToken(
            HISTORY_URL + spoofedUserId,
            aliceToken
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations", hasSize(3)))
            .andExpect(jsonPath("$.operations[0].id")
                .value(aliceNewest.getId()))
            .andExpect(jsonPath("$.operations[1].id")
                .value(aliceMiddle.getId()))
            .andExpect(jsonPath("$.operations[2].id")
                .value(aliceOldest.getId()))
            .andExpect(jsonPath("$.totalElements").value(3));

        getWithToken(
            STATISTICS_URL + spoofedUserId,
            aliceToken
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalOperations").value(3))
            .andExpect(jsonPath("$.encryptionCount").value(2))
            .andExpect(jsonPath("$.decryptionCount").value(1));
    }

    @Test
    void shouldRejectInvalidPaginationParameters()
            throws Exception {

        List<String> invalidQueries = List.of(
            "?page=-1&size=20",
            "?page=0&size=0",
            "?page=0&size=101",
            "?page=10001&size=20",
            "?page=abc&size=20"
        );

        for (String query : invalidQueries) {

            getWithToken(
                HISTORY_URL + query,
                aliceToken
            )
                .andExpect(status().isBadRequest())
                .andExpect(header().string(
                    "Cache-Control", "no-store"
                ))
                .andExpect(jsonPath("$.code")
                    .value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message")
                    .value("Invalid query parameters."));
        }
    }

    @Test
    void shouldRejectUnauthenticatedAccess()
            throws Exception {

        for (String endpoint : queryEndpoints()) {

            mockMvc.perform(get(endpoint))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists(
                    "WWW-Authenticate"
                ));
        }
    }

    @Test
    void shouldRejectInvalidTokens()
            throws Exception {

        for (String endpoint : queryEndpoints()) {

            getWithToken(endpoint, "invalid-token")
                .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void shouldRejectTokensForNonexistentUsers()
            throws Exception {

        long nonexistentUserId = Long.MAX_VALUE;

        assertFalse(
            userRepository.existsById(nonexistentUserId)
        );

        String token =
            jwtTokenService.generateAccessToken(
                nonexistentUserId
            );

        for (String endpoint : queryEndpoints()) {

            getWithToken(endpoint, token)
                .andExpect(status().isUnauthorized());
        }
    }

    @Test
    void shouldKeepNewOperationsIsolatedBetweenUsers()
            throws Exception {

        encrypt(aliceToken);

        String bobPayload = encrypt(bobToken);

        mockMvc.perform(
            post("/api/v1/crypto/decrypt")
                .header(
                    "Authorization",
                    "Bearer " + bobToken
                )
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "keyBase64": "%s",
                        "payloadBase64": "%s",
                        "aadBase64": ""
                    }
                    """.formatted(KEY, bobPayload))
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.plaintextBase64")
                .value(PLAINTEXT));

        assertStatistics(aliceToken, 4, 3, 1);
        assertStatistics(bobToken, 3, 1, 2);

        assertEquals(
            4L,
            operationRepository.countByUserId(
                alice.getId()
            )
        );

        assertEquals(
            3L,
            operationRepository.countByUserId(
                bob.getId()
            )
        );

        getWithToken(HISTORY_URL, aliceToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations", hasSize(4)))
            .andExpect(jsonPath("$.operations[0].operationType")
                .value("ENCRYPT"))
            .andExpect(jsonPath("$.totalElements").value(4));

        getWithToken(HISTORY_URL, bobToken)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.operations", hasSize(3)))
            .andExpect(jsonPath("$.operations[0].operationType")
                .value("DECRYPT"))
            .andExpect(jsonPath("$.totalElements").value(3));
    }

    private void assertProfile(
            User user,
            String token)
            throws Exception {

        getWithToken(PROFILE_URL, token)
            .andExpect(status().isOk())
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.id")
                .value(user.getId()))
            .andExpect(jsonPath("$.username")
                .value(user.getUsername()))
            .andExpect(jsonPath("$.createdAt")
                .isString())
            .andExpect(jsonPath("$.passwordHash")
                .doesNotExist())
            .andExpect(jsonPath("$.password")
                .doesNotExist())
            .andExpect(jsonPath("$.*", hasSize(3)));
    }

    private void assertStatistics(
            String token,
            long total,
            long encryptionCount,
            long decryptionCount)
            throws Exception {

        getWithToken(STATISTICS_URL, token)
            .andExpect(status().isOk())
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andExpect(jsonPath("$.totalOperations")
                .value(total))
            .andExpect(jsonPath("$.encryptionCount")
                .value(encryptionCount))
            .andExpect(jsonPath("$.decryptionCount")
                .value(decryptionCount));
    }

    private ResultActions getWithToken(
            String endpoint,
            String token)
            throws Exception {

        return mockMvc.perform(
            get(endpoint)
                .header(
                    "Authorization",
                    "Bearer " + token
                )
        );
    }

    private String encrypt(String token)
            throws Exception {

        String response = mockMvc.perform(
            post("/api/v1/crypto/encrypt")
                .header(
                    "Authorization",
                    "Bearer " + token
                )
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "keyBase64": "%s",
                        "plaintextBase64": "%s",
                        "aadBase64": ""
                    }
                    """.formatted(KEY, PLAINTEXT))
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.payloadBase64")
                .isString())
            .andReturn()
            .getResponse()
            .getContentAsString();

        return JsonPath.read(
            response,
            "$.payloadBase64"
        );
    }

    private User createUser(String prefix) {

        String username = prefix + "_" +
            UUID.randomUUID().toString()
                .replace("-", "");

        User user = userRepository.saveAndFlush(
            new User(
                username,
                TEST_PASSWORD_HASH,
                LocalDateTime.now(ZoneOffset.UTC)
            )
        );

        createdUserIds.add(user.getId());

        return user;
    }

    private CryptoOperation saveOperation(
            User user,
            OperationType operationType,
            LocalDateTime timestamp) {

        return operationRepository.saveAndFlush(
            new CryptoOperation(
                user.getId(),
                operationType,
                timestamp
            )
        );
    }

    private List<String> queryEndpoints() {

        return List.of(
            PROFILE_URL,
            HISTORY_URL,
            STATISTICS_URL
        );
    }

    private void assertTestDatabase() {

        assertEquals(
            "cryptoflow_test",
            jdbcTemplate.queryForObject(
                "SELECT DATABASE()",
                String.class
            )
        );
    }
}