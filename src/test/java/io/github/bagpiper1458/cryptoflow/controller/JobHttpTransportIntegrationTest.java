package io.github.bagpiper1458.cryptoflow.controller;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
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
            observer.addUrlPatterns(MATRIX);
            observer.setFilter((request, response, chain) -> {
                var http = (HttpServletRequest) request;
                if ("chunked".equalsIgnoreCase(http.getHeader("Transfer-Encoding"))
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
