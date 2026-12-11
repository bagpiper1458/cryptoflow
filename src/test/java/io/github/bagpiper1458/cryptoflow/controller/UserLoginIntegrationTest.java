package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.config.JwtConfiguration;
import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.entity.User;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Duration;
import java.time.Instant;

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
class UserLoginIntegrationTest {

    private static final String PASSWORD =
        "CryptoFlow-Test-Password-2026";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() throws Exception {

        assertEquals(
            "cryptoflow_test",
            jdbcTemplate.queryForObject(
                "SELECT DATABASE()", String.class
            )
        );

        userRepository.deleteAllInBatch();

        mockMvc.perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                        "username": "alice",
                        "password": "%s"
                    }
                    """.formatted(PASSWORD))
        )
            .andExpect(status().isCreated());
    }

    @Test
    void shouldLoginAndReturnValidAccessToken()
            throws Exception {

        String response = login("ALICE", PASSWORD)
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accessToken").isString())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.expiresIn").value(900))
            .andExpect(jsonPath("$.password").doesNotExist())
            .andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(header().string(
                "Cache-Control", "no-store"
            ))
            .andReturn()
            .getResponse()
            .getContentAsString();

        String token = JsonPath.read(
            response, "$.accessToken"
        );

        Jwt jwt = jwtDecoder.decode(token);

        User user = userRepository
            .findByUsername("alice")
            .orElseThrow();

        assertEquals(
            user.getId().toString(),
            jwt.getSubject()
        );

        assertEquals(
            JwtConfiguration.ISSUER,
            jwt.getClaimAsString("iss")
        );

        assertTrue(
            jwt.getAudience().contains(
                JwtConfiguration.AUDIENCE
            )
        );

        assertEquals("HS256", jwt.getHeaders().get("alg"));

        assertNotNull(jwt.getId());
        assertNotNull(jwt.getIssuedAt());
        assertNotNull(jwt.getExpiresAt());

        assertEquals(
            900L,
            Duration.between(
                jwt.getIssuedAt(),
                jwt.getExpiresAt()
            ).toSeconds()
        );

        assertTrue(jwt.getExpiresAt().isAfter(Instant.now()));

        assertFalse(jwt.hasClaim("password"));
        assertFalse(jwt.hasClaim("passwordHash"));

        assertEquals(1L, userRepository.count());
    }

    @Test
    void shouldRejectIncorrectPassword()
            throws Exception {

        login("alice", "Incorrect-Password-2026")
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code")
                .value("INVALID_CREDENTIALS"))
            .andExpect(jsonPath("$.message")
                .value("Invalid username or password."))
            .andExpect(jsonPath("$.accessToken")
                .doesNotExist());
    }

    @Test
    void shouldRejectUnknownUsername()
            throws Exception {

        login("unknown_user", PASSWORD)
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code")
                .value("INVALID_CREDENTIALS"))
            .andExpect(jsonPath("$.message")
                .value("Invalid username or password."))
            .andExpect(jsonPath("$.accessToken")
                .doesNotExist());
    }

    @Test
    void shouldRejectOversizedPassword()
            throws Exception {

        String password = "\u5BC6".repeat(25);

        login("alice", password)
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.code")
                .value("INVALID_CREDENTIALS"));
    }

    @Test
    void shouldRejectMalformedLoginRequest()
            throws Exception {

        mockMvc.perform(
            post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{")
        )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code")
                .value("MALFORMED_REQUEST"));
    }

    @Test
    void shouldRejectTamperedToken()
            throws Exception {

        String response = login("alice", PASSWORD)
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        String token = JsonPath.read(
            response, "$.accessToken"
        );

        String[] parts = token.split("\\.");

        assertEquals(3, parts.length);

        String signature = parts[2];

        char replacement =
            signature.charAt(0) == 'A' ? 'B' : 'A';

        String tamperedToken =
            parts[0] + "." +
            parts[1] + "." +
            replacement + signature.substring(1);

        assertThrows(
            JwtException.class,
            () -> jwtDecoder.decode(tamperedToken)
        );
    }

    private ResultActions login(
            String username,
            String password) throws Exception {

        return mockMvc.perform(
            post("/api/v1/auth/login")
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