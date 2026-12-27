package io.github.bagpiper1458.cryptoflow.security;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.TestUsers;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor;
import io.github.bagpiper1458.cryptoflow.job.JobService;
import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.*;
import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.race;
import static io.github.bagpiper1458.cryptoflow.security.JobRateLimiter.Decision.ALLOW;
import static io.github.bagpiper1458.cryptoflow.security.JobRateLimiter.Route.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

@SpringBootTest(properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Import({MariaDbTestConfiguration.class, TestUsers.class, JobRouteProtectionIntegrationTest.Controls.class})
@DirtiesContext
class JobRouteProtectionIntegrationTest {

    private static final Duration WAIT = Duration.ofSeconds(30);
    private static final long MINUTE = Duration.ofMinutes(1).toNanos();

    @TestConfiguration(proxyBeanMethods = false)
    static class Controls {
        final AtomicLong ticks = new AtomicLong();
        final Set<Thread> workers = ConcurrentHashMap.newKeySet();

        @Bean
        @Primary
        JobRateLimiter boundedLimiter() {
            return new JobRateLimiter(ticks::get, 2);
        }
    }

    @Autowired private Controls controls;
    @Autowired private JobRateLimiter limiter;
    @Autowired private TestUsers users;
    @Autowired private MockMvc mvc;
    @Autowired private JsonMapper mapper;
    @Autowired private BoundedJobExecutor executor;
    @MockitoSpyBean private JwtDecoder decoder;
    @MockitoSpyBean private UserRepository accounts;
    @MockitoSpyBean private JobService jobs;

    @BeforeEach
    void startFreshWindow() {
        controls.ticks.addAndGet(MINUTE);
    }

    @AfterEach
    void drainBeforeCleanup() {
        // Two simultaneous fences behind this test's work account for both actual pool threads.
        var barrier = new CyclicBarrier(2);
        Runnable fence = () -> {
            controls.workers.add(Thread.currentThread());
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        };
        var first = executor.submit(fence);
        var second = executor.submit(fence);
        assertAll(() -> first.await(WAIT), () -> second.await(WAIT));
        users.cleanup();
    }

    @AfterAll
    static void stopTestPool(@Autowired BoundedJobExecutor executor, @Autowired Controls controls) throws Exception {
        assertTrue(executor.shutdown().terminated());
        assertEquals(2, controls.workers.size());
        assertAll(controls.workers.stream().map(worker -> (Executable) () ->
            assertTrue(worker.join(Duration.ofSeconds(5)))));
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder request, String bearer) throws Exception {
        if (bearer != null) {
            request.header("Authorization", bearer);
        }
        var response = mvc.perform(request).andReturn().getResponse();
        assertEquals("no-store", response.getHeader("Cache-Control"));
        if (response.getStatus() != 202) {
            assertNull(response.getHeader("Location"));
        }
        if (response.getStatus() != 401 && response.getStatus() != 403) {
            assertNull(response.getHeader("WWW-Authenticate"));
        }
        if (response.getStatus() != 429) {
            assertNull(response.getHeader("Retry-After"));
        }
        return response;
    }

    private static MockHttpServletRequestBuilder submit(String body) {
        return post(MATRIX).contentType("application/json").content(body);
    }

    private void error(MockHttpServletResponse response, int status, String code) throws Exception {
        assertEquals(status, response.getStatus());
        assertTrue(response.getContentType().startsWith("application/json"));
        var json = mapper.readTree(response.getContentAsByteArray());
        assertEquals(2, json.size());
        assertEquals(code, json.get("code").asString());
        assertFalse(json.get("message").asString().isBlank());
    }

    private void limited(MockHttpServletResponse response, int seconds) throws Exception {
        error(response, 429, "JOB_RATE_LIMIT_EXCEEDED");
        assertEquals(Integer.toString(seconds), response.getHeader("Retry-After"));
    }

    @Test
    void shouldEnforceIndependentGlobalLimitsDuringMixedConcurrentTraffic() throws Exception {
        var tokens = List.of(users.bearer(users.create()), users.bearer(users.create()));
        for (int i = 0; i < 119; i++) {
            assertEquals(ALLOW, limiter.global(SUBMIT).decision());
        }
        for (int i = 0; i < 599; i++) {
            assertEquals(ALLOW, limiter.global(POLL).decision());
        }
        clearInvocations(decoder, accounts);
        var responses = race(8, WAIT, i -> send(i < 4 ? submit(BODY) : get(ROOT + UUID.randomUUID()),
            tokens.get(i % 2)));
        for (int offset : List.of(0, 4)) {
            int expected = offset == 0 ? 202 : 404;
            var batch = responses.subList(offset, offset + 4);
            assertEquals(1, batch.stream().filter(r -> r.getStatus() == expected).count());
            for (var response : batch) {
                if (response.getStatus() != expected) {
                    limited(response, 60);
                }
            }
        }
        assertEquals(2, mockingDetails(decoder).getInvocations().size());
        assertEquals(2, mockingDetails(accounts).getInvocations().stream()
            .filter(call -> call.getMethod().getName().equals("existsById")).count());
        assertEquals(200, mvc.perform(get("/api/v1/users/me").header("Authorization", tokens.getFirst()))
            .andReturn().getResponse().getStatus());
    }

    @Test
    void shouldIsolatePerUserSubmissionAndPollingLimitsUnderMixedTraffic() throws Exception {
        long owner = users.create();
        String a = users.bearer(owner);
        String b = users.bearer(users.create());
        var accepted = send(submit(BODY), a);
        assertEquals(202, accepted.getStatus());
        String location = accepted.getHeader("Location");
        for (int i = 0; i < 8; i++) {
            assertEquals(ALLOW, limiter.user(SUBMIT, owner).decision());
        }
        for (int i = 0; i < 59; i++) {
            assertEquals(ALLOW, limiter.user(POLL, owner).decision());
        }
        var batch = race(6, WAIT, i -> switch (i) {
            case 0 -> send(submit(BODY.replace("64", "32")), a);
            case 1 -> send(get(location), a);
            case 2 -> send(submit(BODY), b);
            case 3 -> send(get(location), b);
            case 4 -> send(get(ROOT + UUID.randomUUID()), b);
            default -> send(submit("{}"), b);
        });
        error(batch.get(0), 400, "VALIDATION_FAILED");
        assertEquals(200, batch.get(1).getStatus());
        assertEquals(202, batch.get(2).getStatus());
        error(batch.get(3), 404, "JOB_NOT_FOUND");
        error(batch.get(4), 404, "JOB_NOT_FOUND");
        assertArrayEquals(batch.get(3).getContentAsByteArray(), batch.get(4).getContentAsByteArray());
        assertEquals(400, batch.get(5).getStatus());
        controls.ticks.addAndGet(MINUTE - TimeUnit.SECONDS.toNanos(1) - 1);
        limited(send(submit(BODY), a), 2);
        limited(send(get(location), a), 2);
        controls.ticks.addAndGet(TimeUnit.SECONDS.toNanos(1));
        limited(send(submit(BODY), a), 1);
        limited(send(get(location), a), 1);
        assertEquals(200, send(get(batch.get(2).getHeader("Location")), b).getStatus());
        verify(jobs, times(2)).submit(anyLong(), any());
        controls.ticks.incrementAndGet();
        assertEquals(202, send(submit(BODY), a).getStatus());
        assertEquals(200, send(get(location), a).getStatus());
    }

    @Test
    void listAndDetailExhaustTheSameGlobalWindowBeforeAuthentication() throws Exception {
        String list = "/api/v1/jobs";
        String detail = ROOT + UUID.randomUUID();
        for (int i = 0; i < 598; i++) {
            assertEquals(ALLOW, limiter.global(POLL).decision());
        }
        String token = users.bearer(users.create());
        error(send(get(detail), token), 404, "JOB_NOT_FOUND");
        error(send(get(list), null), 401, "UNAUTHORIZED");
        clearInvocations(decoder, accounts);
        limited(send(get(detail), token), 60);
        limited(send(get(list), token), 60);
        verifyNoInteractions(decoder, accounts);
        controls.ticks.addAndGet(MINUTE);
        assertEquals(200, send(get(list), token).getStatus());
    }

    @Test
    void listAndDetailChargeOneOwnerWindowBeforeValidation() throws Exception {
        long owner = users.create();
        String token = users.bearer(owner);
        String other = users.bearer(users.create());
        String list = "/api/v1/jobs";
        String detail = ROOT + UUID.randomUUID();
        for (int i = 0; i < 58; i++) {
            assertEquals(ALLOW, limiter.user(POLL, owner).decision());
        }
        error(send(get(list + "?page=32"), token), 400, "VALIDATION_FAILED");
        error(send(get(detail), token), 404, "JOB_NOT_FOUND");
        limited(send(get(list), token), 60);
        limited(send(get(detail), token), 60);
        assertEquals(200, send(get(list), other).getStatus());
        controls.ticks.addAndGet(MINUTE - 1);
        limited(send(get(list), token), 1);
        controls.ticks.incrementAndGet();
        assertEquals(200, send(get(list), token).getStatus());
    }

    @Test
    void cancellationAndSubmissionShareGlobalBudgetBeforeJwtLookup() throws Exception {
        String token = users.bearer(users.create());
        String cancel = ROOT + UUID.randomUUID() + "/cancel";
        for (int i = 0; i < 118; i++) {
            assertEquals(ALLOW, limiter.global(SUBMIT).decision());
        }
        error(send(post(cancel), null), 401, "UNAUTHORIZED");
        error(send(submit(BODY.replace("64", "32")), token), 400, "VALIDATION_FAILED");
        clearInvocations(decoder, accounts);
        limited(send(submit(BODY), token), 60);
        limited(send(post(cancel), token), 60);
        verifyNoInteractions(decoder, accounts);
        assertEquals(200, send(get("/api/v1/jobs"), token).getStatus());
        controls.ticks.addAndGet(MINUTE);
        error(send(post(cancel), token), 404, "JOB_NOT_FOUND");
    }

    @Test
    void concurrentCancellationAndSubmissionShareLastUserSlotWithoutChargingPolls() throws Exception {
        long owner = users.create();
        String token = users.bearer(owner);
        String other = users.bearer(users.create());
        String cancel = ROOT + UUID.randomUUID() + "/cancel";
        for (int i = 0; i < 8; i++) {
            assertEquals(ALLOW, limiter.user(SUBMIT, owner).decision());
        }
        error(send(post(cancel + "?ownerId=2"), token), 400, "VALIDATION_FAILED");
        var responses = race(2, WAIT, i -> send(i == 0 ? post(cancel) : submit(BODY), token));
        assertEquals(1, responses.stream().filter(r -> r.getStatus() == 429).count());
        for (int i = 0; i < 2; i++) {
            var response = responses.get(i);
            if (response.getStatus() == 429) {
                limited(response, 60);
            } else {
                assertEquals(i == 0 ? 404 : 202, response.getStatus());
            }
        }
        limited(send(post(cancel), token), 60);
        limited(send(submit(BODY), token), 60);
        error(send(post(cancel), other), 404, "JOB_NOT_FOUND");
        assertEquals(200, send(get("/api/v1/jobs"), token).getStatus());
        controls.ticks.addAndGet(MINUTE - 1);
        limited(send(post(cancel), token), 1);
        controls.ticks.incrementAndGet();
        error(send(post(cancel), token), 404, "JOB_NOT_FOUND");
    }

    @Test
    void shouldRejectAlternateJobRoutesAndPreserveErrorHeaders() throws Exception {
        long owner = users.create();
        String bearer = users.bearer(owner);
        String id = ROOT + UUID.randomUUID();
        for (var route : List.of(post(MATRIX + "/"), get(id + "/"), post("/api/v1/jobs"),
                post(id), post("/api/v1/Jobs/matrix"), get(id + "/extra"), get(ROOT),
                get("/api/v1/Jobs"), get(URI.create("/api/v1/%6Aobs")), head("/api/v1/jobs"),
                delete("/api/v1/jobs"), post(id + "/cancel/"), post(id + "/Cancel"),
                post(id + "/cancel/extra"), post(URI.create(id + "/%63ancel")),
                post(URI.create("/api/v1/%6Aobs/" + UUID.randomUUID() + "/cancel")),
                patch(id + "/cancel"), post("/api/v1/jobs/cancel"))) {
            var denied = send(route, bearer);
            error(denied, 403, "FORBIDDEN");
            assertEquals("Bearer", denied.getHeader("WWW-Authenticate"));
        }
        verifyNoInteractions(jobs);
        for (var route : JobRateLimiter.Route.values()) {
            for (int i = 0; i < (route == SUBMIT ? 120 : 600); i++) {
                assertEquals(ALLOW, limiter.global(route).decision());
            }
            for (int i = 0; i < (route == SUBMIT ? 10 : 60); i++) {
                assertEquals(ALLOW, limiter.user(route, owner).decision());
            }
        }
        controls.ticks.addAndGet(MINUTE);
        var absent = send(post(MATRIX + "/"), null);
        error(absent, 401, "UNAUTHORIZED");
        assertEquals("Bearer", absent.getHeader("WWW-Authenticate"));
        var missing = send(submit(BODY), null);
        error(missing, 401, "UNAUTHORIZED");
        assertEquals("Bearer", missing.getHeader("WWW-Authenticate"));
        var invalid = send(get(id), "Bearer invalid");
        error(invalid, 401, "UNAUTHORIZED");
        assertEquals("Bearer error=\"invalid_token\"", invalid.getHeader("WWW-Authenticate"));
        error(send(get(ROOT + "bad-id"), bearer), 400, "VALIDATION_FAILED");
        error(send(submit("!".repeat(4097)), bearer), 413, "JOB_REQUEST_TOO_LARGE");
        error(send(post(MATRIX).contentType("text/plain").content(BODY), bearer),
            415, "JOB_UNSUPPORTED_MEDIA_TYPE");
        verifyNoInteractions(jobs);
        error(send(get(id), bearer), 404, "JOB_NOT_FOUND");
        assertEquals(202, send(submit(BODY), bearer).getStatus());
    }

    @Test
    void shouldRecoverBoundedLimiterStorageWithoutEvictingActiveOwners() throws Exception {
        long owner = users.create();
        String a = users.bearer(owner);
        String b = users.bearer(users.create());
        String c = users.bearer(users.create());
        String unknown = ROOT + UUID.randomUUID();
        error(send(get(unknown), a), 404, "JOB_NOT_FOUND");
        error(send(get(unknown), b), 404, "JOB_NOT_FOUND");
        controls.ticks.incrementAndGet();
        for (int i = 0; i < 10; i++) {
            assertEquals(ALLOW, limiter.user(SUBMIT, owner).decision());
        }
        error(send(get(unknown), b), 404, "JOB_NOT_FOUND");
        controls.ticks.addAndGet(MINUTE - 1);
        // Both original polls expired, but A still has submissions and B still has a poll.
        error(send(get(unknown), c), 503, "JOB_SERVICE_UNAVAILABLE");
        limited(send(submit(BODY), a), 1);
        error(send(get(unknown), b), 404, "JOB_NOT_FOUND");
        controls.ticks.incrementAndGet();
        error(send(get(unknown), c), 404, "JOB_NOT_FOUND");
        error(send(get(unknown), a), 503, "JOB_SERVICE_UNAVAILABLE");
        error(send(get(unknown), b), 404, "JOB_NOT_FOUND");
        verify(jobs, never()).submit(anyLong(), any());
    }
}
