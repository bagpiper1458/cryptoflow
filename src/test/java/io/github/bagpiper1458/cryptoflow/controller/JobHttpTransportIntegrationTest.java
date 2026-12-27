package io.github.bagpiper1458.cryptoflow.controller;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.TestUsers;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor;
import io.github.bagpiper1458.cryptoflow.job.JobService;
import io.github.bagpiper1458.cryptoflow.job.JobStatus;

import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "spring.autoconfigure.exclude=",
    "spring.flyway.enabled=true",
    "spring.jpa.hibernate.ddl-auto=validate",
    "spring.jpa.open-in-view=false",
    "spring.sql.init.mode=never",
    "server.address=127.0.0.1"
})
@Import({MariaDbTestConfiguration.class, TestUsers.class, JobHttpTransportIntegrationTest.Observation.class})
class JobHttpTransportIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class Observation {
        @Bean
        FilterRegistrationBean<Filter> framingObserver() {
            var observer = new FilterRegistrationBean<Filter>();
            observer.setOrder(Ordered.HIGHEST_PRECEDENCE);
            observer.addUrlPatterns("/api/v1/jobs/*");
            observer.setFilter((request, response, chain) -> {
                var http = (HttpServletRequest) request;
                String uri = http.getRequestURI();
                boolean observedRoute = uri.equals(MATRIX) || uri.equals("/api/v1/jobs")
                    || uri.matches("/api/v1/jobs/[0-9a-f-]{36}/cancel");
                if (observedRoute && "chunked".equalsIgnoreCase(http.getHeader("Transfer-Encoding"))
                        && http.getHeader("Content-Length") == null && http.getContentLengthLong() == -1) {
                    ((HttpServletResponse) response).setHeader("X-Test-Chunked", "observed");
                }
                chain.doFilter(request, response);
            });
            return observer;
        }
    }

    @LocalServerPort private int port;
    @Autowired private TestUsers users;
    @Autowired private JobService jobs;
    @Autowired private BoundedJobExecutor executor;
    @Autowired private JsonMapper mapper;

    @AfterEach
    void cleanup() {
        users.cleanup();
    }

    @Test
    void tomcatReceivesChunkedBodiesAndRejectsTheFirstExcessByte() throws Exception {
        long owner = users.create();
        String bearer = users.bearer(owner);
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5)).build()) {
            for (int size : new int[] {BODY.length(), 4095, 4096, 4097}) {
                byte[] body = (BODY + " ".repeat(size - BODY.length())).getBytes(UTF_8);
                assertEquals(size, body.length);
                var response = send(client, bearer, body);
                if (size <= 4096) {
                    assertEquals(202, response.statusCode());
                    String id = mapper.readTree(response.body()).get("jobId").asString();
                    assertEquals(ROOT + id, response.headers().firstValue("Location").orElseThrow());
                    awaitSuccess(owner, UUID.fromString(id));
                } else {
                    assertTooLarge(response);
                }
            }
            assertTooLarge(send(client, bearer, "!".repeat(4097).getBytes(UTF_8)));
        }
    }

    @Test
    void listingRequiresAnEmptyBodyForFixedAndChunkedRequests() throws Exception {
        String bearer = users.bearer(users.create());
        var uri = URI.create("http://127.0.0.1:" + port + "/api/v1/jobs?size=1");
        try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5)).build()) {
            var chunked = HttpRequest.BodyPublishers.ofByteArrays(List.of(new byte[] {1}, new byte[] {2}));
            assertEquals(-1L, chunked.contentLength());
            for (var body : List.of(HttpRequest.BodyPublishers.noBody(),
                    HttpRequest.BodyPublishers.ofString(" "), chunked)) {
                var request = HttpRequest.newBuilder(uri).header("Authorization", bearer)
                    .timeout(Duration.ofSeconds(10)).method("GET", body).build();
                var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
                assertEquals(HttpClient.Version.HTTP_1_1, response.version());
                assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
                if (body.contentLength() < 0) {
                    assertEquals("observed", response.headers().firstValue("X-Test-Chunked").orElseThrow());
                }
                var json = mapper.readTree(response.body());
                if (body.contentLength() == 0) {
                    assertEquals(200, response.statusCode());
                    assertEquals(0, json.get("jobs").size());
                } else {
                    assertEquals(400, response.statusCode());
                    assertEquals("VALIDATION_FAILED", json.get("code").asString());
                }
            }
        }
    }

    @Test
    void tomcatRejectsNonemptyCancellationBeforeAnEmptyPostCancelsTheSameJob() throws Exception {
        String token = users.bearer(users.create());
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        Runnable block = () -> {
            started.countDown();
            try {
                assertTrue(release.await(30, TimeUnit.SECONDS));
            } catch (InterruptedException failure) {
                throw new AssertionError(failure);
            }
        };
        try (var client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5)).build()) {
            var first = executor.submit(block);
            var second = executor.submit(block);
            try (AutoCloseable cleanup = () -> {
                release.countDown();
                assertAll(() -> first.await(Duration.ofSeconds(10)), () -> second.await(Duration.ofSeconds(10)));
            }) {
                assertTrue(started.await(10, TimeUnit.SECONDS));
                String base = "http://127.0.0.1:" + port;
                var submission = HttpRequest.newBuilder(URI.create(base + MATRIX))
                    .header("Authorization", token).header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(10)).POST(HttpRequest.BodyPublishers.ofString(BODY)).build();
                var accepted = client.send(submission, HttpResponse.BodyHandlers.discarding());
                assertEquals(202, accepted.statusCode());
                var uri = URI.create(base + accepted.headers().firstValue("Location").orElseThrow() + "/cancel");
                var chunked = HttpRequest.BodyPublishers.ofByteArrays(List.of(new byte[] {1}, new byte[] {2}));
                assertEquals(-1L, chunked.contentLength());
                for (var body : List.of(HttpRequest.BodyPublishers.ofString(" "), chunked,
                        HttpRequest.BodyPublishers.noBody())) {
                    var request = HttpRequest.newBuilder(uri).header("Authorization", token)
                        .timeout(Duration.ofSeconds(10)).POST(body).build();
                    var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
                    assertEquals(HttpClient.Version.HTTP_1_1, response.version());
                    assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
                    assertTrue(response.headers().firstValue("Location").isEmpty());
                    if (body == chunked) {
                        assertEquals("observed", response.headers().firstValue("X-Test-Chunked").orElseThrow());
                    }
                    var json = mapper.readTree(response.body());
                    if (body.contentLength() == 0) {
                        assertEquals(200, response.statusCode());
                        assertEquals("CANCELLED", json.get("status").asString());
                    } else {
                        assertEquals(400, response.statusCode());
                        assertEquals("VALIDATION_FAILED", json.get("code").asString());
                    }
                }
            }
        } finally {
            release.countDown();
        }
    }

    private HttpResponse<byte[]> send(HttpClient client, String bearer, byte[] bytes) throws Exception {
        int last = bytes.length - 1;
        var publisher = HttpRequest.BodyPublishers.ofByteArrays(List.of(
            Arrays.copyOfRange(bytes, 0, 16), Arrays.copyOfRange(bytes, 16, last),
            Arrays.copyOfRange(bytes, last, bytes.length)));
        assertEquals(-1L, publisher.contentLength());
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + MATRIX))
            .header("Authorization", bearer).header("Content-Type", "application/json; charset=UTF-8")
            .timeout(Duration.ofSeconds(10)).POST(publisher).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(HttpClient.Version.HTTP_1_1, response.version());
        assertEquals("observed", response.headers().firstValue("X-Test-Chunked").orElseThrow());
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());
        return response;
    }

    private void assertTooLarge(HttpResponse<byte[]> response) {
        assertEquals(413, response.statusCode());
        assertEquals("JOB_REQUEST_TOO_LARGE", mapper.readTree(response.body()).get("code").asString());
    }

    private void awaitSuccess(long owner, UUID id) {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (deadline - System.nanoTime() > 0) {
            var snapshot = jobs.findOwned(owner, id).orElseThrow();
            if (snapshot.completedAt() != null) {
                assertEquals(JobStatus.SUCCEEDED, snapshot.status());
                return;
            }
            Thread.yield();
        }
        fail("Job did not complete");
    }
}
