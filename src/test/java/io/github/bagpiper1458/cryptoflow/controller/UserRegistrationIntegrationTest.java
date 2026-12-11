package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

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
class UserRegistrationIntegrationTest {

    private static final String PASSWORD =
        "CryptoFlow-Test-Password-2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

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

        userRepository.deleteAllInBatch();
    }

    @Test
    void shouldRegisterUserWithHashedPassword()
            throws Exception {

        register("Alice", PASSWORD)
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.username").value("alice"))
            .andExpect(jsonPath("$.createdAt").exists())
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ));

        User user = userRepository
            .findByUsername("alice")
            .orElseThrow();

        assertNotEquals(PASSWORD, user.getPasswordHash());

        assertTrue(passwordEncoder.matches(
            PASSWORD, user.getPasswordHash()
        ));

        assertEquals(1L, userRepository.count());
    }

    @Test
    void shouldRejectDuplicateUsername()
            throws Exception {

        register("alice", PASSWORD)
            .andExpect(status().isCreated());

        register("ALICE", PASSWORD)
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("USERNAME_ALREADY_EXISTS"));

        assertEquals(1L, userRepository.count());
    }

    @Test
    void shouldRejectInvalidUsername()
            throws Exception {

        register("invalid username", PASSWORD)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code")
                .value("VALIDATION_FAILED"));

        assertEquals(0L, userRepository.count());
    }

    @Test
    void shouldRejectShortPassword()
            throws Exception {

        register("alice", "short")
            .andExpect(status().isBadRequest());

        assertEquals(0L, userRepository.count());
    }

    @Test
    void shouldRejectPasswordExceedingBcryptByteLimit()
            throws Exception {

        String oversizedPassword = "\u5BC6".repeat(25);

        register("alice", oversizedPassword)
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code")
                .value("VALIDATION_FAILED"));

        assertEquals(0L, userRepository.count());
    }

    @Test
    void shouldRejectMissingPassword()
            throws Exception {

        mockMvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "username": "alice"
                    }
                    """)
        )
            .andExpect(status().isBadRequest());

        assertEquals(0L, userRepository.count());
    }

    @Test
    void shouldRejectMalformedJson()
            throws Exception {

        mockMvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{")
        )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code")
                .value("MALFORMED_REQUEST"));

        assertEquals(0L, userRepository.count());
    }

    @Test
    void shouldGenerateDifferentHashesForSamePassword()
            throws Exception {

        register("alice", PASSWORD)
            .andExpect(status().isCreated());

        register("bob", PASSWORD)
            .andExpect(status().isCreated());

        User alice = userRepository
            .findByUsername("alice")
            .orElseThrow();

        User bob = userRepository
            .findByUsername("bob")
            .orElseThrow();

        assertNotEquals(
            alice.getPasswordHash(),
            bob.getPasswordHash()
        );

        assertTrue(passwordEncoder.matches(
            PASSWORD, alice.getPasswordHash()
        ));

        assertTrue(passwordEncoder.matches(
            PASSWORD, bob.getPasswordHash()
        ));
    }

    private ResultActions register(
            String username,
            String password) throws Exception {

        return mockMvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "username": "%s",
                        "password": "%s"
                    }
                    """.formatted(username, password))
        );
    }
}