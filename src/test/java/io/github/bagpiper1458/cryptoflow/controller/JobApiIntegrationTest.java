package io.github.bagpiper1458.cryptoflow.controller;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Scope;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.config.JwtConfiguration;
import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginResponse;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.job.JobService;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
import io.github.bagpiper1458.cryptoflow.security.JobGlobalRateLimitFilter;
import io.github.bagpiper1458.cryptoflow.security.JobRequestFilter;
import io.github.bagpiper1458.cryptoflow.security.JwtTokenService;
import io.github.bagpiper1458.cryptoflow.service.AuthService;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({MariaDbTestConfiguration.class, JobApiIntegrationTest.TestUsers.class})
public class JobApiIntegrationTest {

    public static final String ROOT = "/api/v1/jobs/";
    public static final String MATRIX = ROOT + "matrix";
    public static final String BODY = """
        {"matrixType":"CIRCULANT","dimension":64,"vectorCount":2,"fixtureId":"STANDARD_1"}
        """;

    /** Per-test committed fixtures shared by the HTTP suites. */
    @Scope("prototype")
    public static class TestUsers {
        @Autowired private JdbcTemplate jdbc;
        @Autowired private AuthService auth;
        @Autowired private JwtTokenService tokens;
        @Autowired private UserRepository users;
        private final Set<Long> ids = new HashSet<>();

        private void checkDatabase() {
            assertEquals("cryptoflow_test", jdbc.queryForObject("SELECT DATABASE()", String.class));
        }

        public long create() {
            return create(new LoginRequest("job_" + UUID.randomUUID().toString().replace("-", ""),
                UUID.randomUUID().toString()));
        }

        private long create(LoginRequest login) {
            checkDatabase();
            long id = auth.register(new RegisterRequest(login.username(), login.password())).id();
            ids.add(id);
            return id;
        }

        public String bearer(long id) {
            return "Bearer " + tokens.generateAccessToken(id);
        }

        public void cleanup() {
            checkDatabase();
            for (long id : ids) {
                jdbc.update("DELETE FROM crypto_operations WHERE user_id = ?", id);
            }
            users.deleteAllById(ids);
        }
    }

    @Autowired private TestUsers users;
    @Autowired private MockMvc mvc;
    @Autowired private JsonMapper mapper;
    @Autowired private JwtEncoder encoder;
    @Autowired private CryptoOperationRepository operations;
    @Autowired private SecurityFilterChain chain;
    @MockitoSpyBean private JobService jobs;

    @AfterEach
    void clean() {
        users.cleanup();
    }

    private ResultActions request(MockHttpServletRequestBuilder builder, String bearer) throws Exception {
        if (bearer != null) {
            builder.header("Authorization", bearer);
        }
        return mvc.perform(builder).andExpect(header().string("Cache-Control", "no-store"));
    }

    private MockHttpServletRequestBuilder submit(String body) {
        return post(MATRIX).contentType("application/json").content(body);
    }

    @Test
    void filtersAreRegisteredOnceOnTheCorrectSidesOfAuthenticationAndAuthorization() {
        var types = chain.getFilters().stream().map(Object::getClass).toList();
        int previous = -1;
        for (Class<?> filter : List.of(JobGlobalRateLimitFilter.class, BearerTokenAuthenticationFilter.class,
                AuthorizationFilter.class, JobRequestFilter.class)) {
            int index = types.indexOf(filter);
            assertTrue(index > previous, filter.getSimpleName());
            assertEquals(index, types.lastIndexOf(filter));
            previous = index;
        }
    }

    @Test
    void loginSubmitAndPollWithOwnerIsolationAndNoCryptoHistory() throws Exception {
        var login = new LoginRequest("job_" + UUID.randomUUID().toString().replace("-", ""),
            UUID.randomUUID().toString());
        long owner = users.create(login);
        long other = users.create();
        var signedIn = mvc.perform(post("/api/v1/auth/login").contentType("application/json")
                .content(mapper.writeValueAsBytes(login)))
            .andExpect(status().isOk()).andReturn().getResponse();
        String bearer = "Bearer " + mapper.readValue(signedIn.getContentAsByteArray(), LoginResponse.class)
            .accessToken();
        long before = operations.count();
        var accepted = request(submit(BODY), bearer).andExpect(status().isAccepted())
            .andExpect(jsonPath("$.jobType").value("MATRIX_VERIFICATION"))
            .andExpect(jsonPath("$.status").doesNotHaveJsonPath())
            .andReturn().getResponse();
        String id = mapper.readTree(accepted.getContentAsByteArray()).get("jobId").asString();
        String location = ROOT + UUID.fromString(id);
        assertEquals(location, accepted.getHeader("Location"));
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (jobs.findOwned(owner, UUID.fromString(id)).orElseThrow().completedAt() == null) {
            if (end - System.nanoTime() <= 0) {
                fail("Job did not complete");
            }
            Thread.yield();
        }
        request(get(location), bearer).andExpect(status().isOk())
            .andExpect(jsonPath("$.jobId").value(id))
            .andExpect(jsonPath("$.jobType").value("MATRIX_VERIFICATION"))
            .andExpect(jsonPath("$.status").value("SUCCEEDED"))
            .andExpect(jsonPath("$.result.matrixType").value("CIRCULANT"))
            .andExpect(jsonPath("$.result.dimension").value(64))
            .andExpect(jsonPath("$.result.vectorsVerified").value(2))
            .andExpect(jsonPath("$.result.allMatched").value(true))
            .andExpect(jsonPath("$.ownerId").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.error").doesNotHaveJsonPath());
        String unknown = request(get(ROOT + UUID.randomUUID()), bearer).andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND")).andReturn().getResponse().getContentAsString();
        request(get(location).header("X-User-Id", owner).header("X-Owner-Id", owner), users.bearer(other))
            .andExpect(status().isNotFound()).andExpect(content().string(unknown));
        assertEquals(before, operations.count());
        assertEquals(0, operations.countByUserId(owner));
    }

    @Test
    void rejectsInvalidCredentialsOnAllJobRoutesWithSafeChallenges() throws Exception {
        long owner = users.create();
        String valid = users.bearer(owner);
        int offset = valid.lastIndexOf('.') + 1;
        byte[] bytes = Base64.getUrlDecoder().decode(valid.substring(offset));
        bytes[0] ^= 1;
        String modified = valid.substring(0, offset) + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String issuer = JwtConfiguration.ISSUER;
        String audience = JwtConfiguration.AUDIENCE;
        Instant expiry = Instant.now().plusSeconds(900);
        for (String token : List.of("Bearer invalid", modified, users.bearer(Long.MAX_VALUE),
                signed(owner, issuer, audience, Instant.now().minusSeconds(600)),
                signed(owner, "other", audience, expiry), signed(owner, issuer, "other", expiry),
                signed(owner, issuer, audience, null), signed(0, issuer, audience, expiry))) {
            unauthorized(token, "Bearer error=\"invalid_token\"");
        }
        unauthorized(null, "Bearer");
        verifyNoInteractions(jobs);
    }

    private void unauthorized(String token, String challenge) throws Exception {
        for (var builder : List.of(submit(BODY), get(ROOT + UUID.randomUUID()), get("/api/v1/jobs"),
                post(ROOT + UUID.randomUUID() + "/cancel"))) {
            request(builder, token).andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", challenge))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        }
    }

    private String signed(long owner, String issuer, String audience, Instant expiry) {
        var claims = JwtClaimsSet.builder().issuer(issuer).subject(Long.toString(owner))
            .audience(List.of(audience)).issuedAt(Instant.now().minusSeconds(1200));
        if (expiry != null) {
            claims.expiresAt(expiry);
        }
        var header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    @Test
    void unsupportedMethodsAndResourcesRemainForbidden() throws Exception {
        String bearer = users.bearer(users.create());
        String id = ROOT + UUID.randomUUID();
        for (var builder : List.of(get(ROOT), get(MATRIX), put(MATRIX), patch(id),
                delete(id), head(id), options(id), get(id + "/cancel"), put(id + "/cancel"),
                delete(id + "/cancel"), post(id + "/retry"), get(id + "/admin"))) {
            request(builder, bearer).andExpect(status().isForbidden())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        }
        verifyNoInteractions(jobs);
    }

    @Test
    void rejectsOverridesMalformedAndOversizedRequestsWithoutAdmission() throws Exception {
        String bearer = users.bearer(users.create());
        request(submit(BODY.replace("}", ",\"ownerId\":2}")), bearer).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
        request(submit(BODY).queryParam("userId", "2"), bearer).andExpect(status().isBadRequest());
        request(get(ROOT + UUID.randomUUID()).queryParam("ownerId", "2"), bearer)
            .andExpect(status().isBadRequest());
        request(get(ROOT + "bad-id"), bearer).andExpect(status().isBadRequest());
        request(submit(BODY.replace("64", "\"64\"")), bearer).andExpect(status().isBadRequest());
        request(submit(BODY.replace("64", "32")), bearer).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        request(submit(BODY + " {}"), bearer).andExpect(status().isBadRequest());
        request(submit("!".repeat(4097)), bearer).andExpect(status().is(413))
            .andExpect(jsonPath("$.code").value("JOB_REQUEST_TOO_LARGE"));
        request(submit(BODY).header("Content-Encoding", "gzip"), bearer)
            .andExpect(status().isUnsupportedMediaType());
        request(post(MATRIX).content(BODY), bearer).andExpect(status().isUnsupportedMediaType());
        request(post(MATRIX).contentType("text/plain").content(BODY), bearer)
            .andExpect(status().isUnsupportedMediaType());
        verifyNoInteractions(jobs);
    }

    @Test
    void enforcesUserSubmissionAndPollLimitsAcrossTokensAndIgnoresForwardedAddresses() throws Exception {
        long owner = users.create();
        String bearer = users.bearer(owner);
        for (int i = 0; i < 10; i++) {
            request(submit("{}"), bearer).andExpect(status().isBadRequest());
        }
        request(submit(BODY).header("X-Forwarded-For", "192.0.2.1"), users.bearer(owner))
            .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"))
            .andExpect(jsonPath("$.code").value("JOB_RATE_LIMIT_EXCEEDED"));
        for (int i = 0; i < 60; i++) {
            request(get(ROOT + "bad-id"), bearer).andExpect(status().isBadRequest());
        }
        request(get(ROOT + UUID.randomUUID()), users.bearer(owner))
            .andExpect(status().isTooManyRequests()).andExpect(header().exists("Retry-After"));
        request(submit("{}"), users.bearer(users.create())).andExpect(status().isBadRequest());
        verifyNoInteractions(jobs);
    }

    @Test
    void largeSynchronousEncryptionStillUsesExistingLimits() throws Exception {
        var random = new SecureRandom();
        byte[] key = new byte[16];
        byte[] data = new byte[8192];
        random.nextBytes(key);
        random.nextBytes(data);
        var encode = Base64.getEncoder();
        byte[] content = mapper.writeValueAsBytes(
            new EncryptRequest(encode.encodeToString(key), encode.encodeToString(data), ""));
        assertTrue(content.length > 4096);
        request(post("/api/v1/crypto/encrypt").contentType("application/json").content(content),
            users.bearer(users.create())).andExpect(status().isOk());
        verifyNoInteractions(jobs);
    }
}
