package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.entity.CryptoOperation;
import io.github.bagpiper1458.cryptoflow.entity.OperationType;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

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
@AutoConfigureMockMvc
@Import(MariaDbTestConfiguration.class)
class CryptoPersistenceIntegrationTest {

    private static final String KEY =
        "AAECAwQFBgcICQoLDA0ODw==";

    private static final String PLAINTEXT =
        "SGVsbG8sIENyeXB0b0Zsb3ch";

    private static final String AAD =
        "Y3J5cHRvZmxvdy10ZXN0";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CryptoOperationRepository repository;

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
    void shouldRecordSuccessfulEncryption() throws Exception {
        LocalDateTime before =
            LocalDateTime.now(ZoneOffset.UTC);

        encrypt();

        LocalDateTime after =
            LocalDateTime.now(ZoneOffset.UTC);

        List<CryptoOperation> operations = repository.findAll();

        assertEquals(1, operations.size());

        CryptoOperation operation = operations.getFirst();

        assertNotNull(operation.getId());

        assertEquals(
            OperationType.ENCRYPT,
            operation.getOperationType()
        );

        assertFalse(
            operation.getCreatedAt()
                .isBefore(before.minusSeconds(1))
        );

        assertFalse(
            operation.getCreatedAt()
                .isAfter(after.plusSeconds(1))
        );
    }

    @Test
    void shouldRecordSuccessfulDecryption() throws Exception {
        String payload = encrypt();

        mockMvc.perform(
            post("/api/v1/crypto/decrypt")
                .contentType(MediaType.APPLICATION_JSON)
                .content(decryptBody(payload, AAD))
        )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.plaintextBase64")
                .value(PLAINTEXT));

        assertEquals(2L, repository.count());

        assertEquals(
            1L,
            repository.countByOperationType(OperationType.ENCRYPT)
        );

        assertEquals(
            1L,
            repository.countByOperationType(OperationType.DECRYPT)
        );
    }

    @Test
    void shouldNotRecordInvalidEncryptionRequest() throws Exception {
        mockMvc.perform(
            post("/api/v1/crypto/encrypt")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "keyBase64": "invalid",
                        "plaintextBase64": "SGVsbG8=",
                        "aadBase64": ""
                    }
                    """)
        )
            .andExpect(status().isBadRequest());

        assertEquals(0L, repository.count());
    }

    @Test
    void shouldNotRecordFailedDecryption() throws Exception {
        String payload = encrypt();

        mockMvc.perform(
            post("/api/v1/crypto/decrypt")
                .contentType(MediaType.APPLICATION_JSON)
                .content(decryptBody(payload, "d3JvbmctYWFk"))
        )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code")
                .value("DECRYPTION_FAILED"));

        assertEquals(1L, repository.count());

        assertEquals(
            0L,
            repository.countByOperationType(OperationType.DECRYPT)
        );
    }

    private String encrypt() throws Exception {
        String response = mockMvc.perform(
            post("/api/v1/crypto/encrypt")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "keyBase64": "%s",
                        "plaintextBase64": "%s",
                        "aadBase64": "%s"
                    }
                    """.formatted(KEY, PLAINTEXT, AAD))
        )
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        return JsonPath.read(response, "$.payloadBase64");
    }

    private String decryptBody(String payload, String aad) {
        return """
            {
                "keyBase64": "%s",
                "payloadBase64": "%s",
                "aadBase64": "%s"
            }
            """.formatted(KEY, payload, aad);
    }
}