package io.github.bagpiper1458.cryptoflow.controller;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import io.github.bagpiper1458.cryptoflow.config.MariaDbTestConfiguration;
import io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.TestUsers;
import io.github.bagpiper1458.cryptoflow.job.BoundedJobExecutor;
import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;

import static io.github.bagpiper1458.cryptoflow.controller.JobApiIntegrationTest.*;
import static io.github.bagpiper1458.cryptoflow.job.JobLifecycleConcurrencyTest.race;
import static org.junit.jupiter.api.Assertions.*;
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
@Import({MariaDbTestConfiguration.class, TestUsers.class})
class JobListingIntegrationTest {

    private static final String LIST = "/api/v1/jobs";
    private static final Duration WAIT = Duration.ofSeconds(15);
    @Autowired private TestUsers users;
    @Autowired private MockMvc mvc;
    @Autowired private BoundedJobExecutor executor;
    @Autowired private CryptoOperationRepository operations;

    @AfterEach
    void cleanup() {
        users.cleanup();
    }

    private ResultActions list(MockHttpServletRequestBuilder request, String token) throws Exception {
        return mvc.perform(request.header("Authorization", token))
            .andExpect(header().string("Cache-Control", "no-store"))
            .andExpect(header().doesNotExist("Location"));
    }

    private String submit(String token) throws Exception {
        String location = mvc.perform(post(MATRIX).header("Authorization", token)
                .contentType("application/json").content(BODY))
            .andExpect(status().isAccepted()).andReturn().getResponse().getHeader("Location");
        assertNotNull(location);
        return location.substring(ROOT.length());
    }

    // Both workers must pass the fence after completing all earlier submissions.
    private void awaitJobs() {
        var barrier = new CyclicBarrier(2);
        Runnable fence = () -> {
            try {
                barrier.await(10, TimeUnit.SECONDS);
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        };
        var first = executor.submit(fence);
        var second = executor.submit(fence);
        assertAll(() -> first.await(WAIT), () -> second.await(WAIT));
    }

    @Test
    void listsOnlyTheAuthenticatedOwnersJobsWithoutCreatingHistory() throws Exception {
        long a = users.create();
        long b = users.create();
        long before = operations.count();
        var tokens = List.of(users.bearer(a), users.bearer(b));
        var ids = List.of(submit(tokens.getFirst()), submit(tokens.getLast()));
        awaitJobs();
        race(4, WAIT, i -> {
            int owner = i % 2;
            return list(get(LIST + "?status=SUCCEEDED&size=1&page=0")
                    .header("X-Owner-Id", owner == 0 ? b : a), tokens.get(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.jobs.length()").value(1))
                .andExpect(jsonPath("$.jobs[0].jobId").value(ids.get(owner)))
                .andExpect(jsonPath("$.jobs[0].status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.jobs[0].result.allMatched").value(true))
                .andExpect(jsonPath("$.jobs[0].ownerId").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.jobs[0].handle").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.jobs[0].error").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.hasNext").value(false))
                .andExpect(jsonPath("$.activeCount").value(0));
        });
        assertEquals(before, operations.count());
        assertEquals(0, operations.countByUserId(a));
        assertEquals(0, operations.countByUserId(b));
    }

    @Test
    void returnsAccurateEmptyAndBeyondLastPages() throws Exception {
        String token = users.bearer(users.create());
        list(get(LIST), token).andExpect(status().isOk())
            .andExpect(jsonPath("$.jobs").isEmpty())
            .andExpect(jsonPath("$.page").value(0))
            .andExpect(jsonPath("$.size").value(10))
            .andExpect(jsonPath("$.totalElements").value(0))
            .andExpect(jsonPath("$.totalPages").value(0))
            .andExpect(jsonPath("$.hasNext").value(false))
            .andExpect(jsonPath("$.activeCount").value(0));
        submit(token);
        awaitJobs();
        list(get(LIST + "?page=31&size=32"), token).andExpect(status().isOk())
            .andExpect(jsonPath("$.jobs").isEmpty())
            .andExpect(jsonPath("$.page").value(31))
            .andExpect(jsonPath("$.size").value(32))
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.totalPages").value(1))
            .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    void rejectsAmbiguousQueriesAndBodiesWithSafeErrors() throws Exception {
        String token = users.bearer(users.create());
        for (String query : List.of("ownerId=42", "page=1&page=2", "status=running", "size=0",
                "sort=jobId", "page=32", "status=" + "X".repeat(250))) {
            list(get(LIST + "?" + query), token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.message").value("Invalid job request."));
        }
        list(get(LIST).content("{}"), token).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        list(get(LIST).header("Content-Encoding", "gzip"), token)
            .andExpect(status().isUnsupportedMediaType())
            .andExpect(jsonPath("$.code").value("JOB_UNSUPPORTED_MEDIA_TYPE"));
    }
}
