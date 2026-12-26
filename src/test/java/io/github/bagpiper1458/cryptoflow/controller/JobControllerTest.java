package io.github.bagpiper1458.cryptoflow.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import io.github.bagpiper1458.cryptoflow.exception.JobExceptionHandler;
import io.github.bagpiper1458.cryptoflow.job.JobService;
import io.github.bagpiper1458.cryptoflow.job.JobService.Rejection;
import io.github.bagpiper1458.cryptoflow.job.JobService.SubmissionRejected;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot;
import io.github.bagpiper1458.cryptoflow.job.JobSnapshot.FailureCode;
import io.github.bagpiper1458.cryptoflow.job.MatrixJobResult;
import io.github.bagpiper1458.cryptoflow.security.JobRequestFilter;

import static io.github.bagpiper1458.cryptoflow.job.JobStatus.*;
import static io.github.bagpiper1458.cryptoflow.job.MatrixJobCommand.MatrixType.TOEPLITZ;
import static java.nio.charset.StandardCharsets.UTF_8;
import static java.util.Optional.of;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class JobControllerTest {

    private static final UUID ID = UUID.randomUUID();
    private static final String JOB = "/api/v1/jobs/" + ID;
    private static final String MATRIX = "/api/v1/jobs/matrix";
    private static final byte[] BODY = """
        {"matrixType":"TOEPLITZ","dimension":64,"vectorCount":1,"fixtureId":"IDENTITY"}
        """.getBytes(UTF_8);
    private static final Instant NOW = Instant.parse("2026-01-01T00:00:00Z");
    private final JobService jobs = mock(JobService.class);
    private final JwtAuthenticationToken principal = new JwtAuthenticationToken(
        Jwt.withTokenValue(UUID.randomUUID().toString()).header("typ", "JWT").subject("7").build(), List.of());
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new JobController(jobs))
        .setControllerAdvice(new JobExceptionHandler())
        .alwaysExpect(header().string("Cache-Control", "no-store"))
        .build();

    @Test
    void usesSubmittedIdWithoutGuessingStateOrPolling() throws Exception {
        when(jobs.submit(eq(7L), any())).thenReturn(ID);
        mvc.perform(post(MATRIX).principal(principal).requestAttr(JobRequestFilter.BODY, BODY))
            .andExpect(status().isAccepted())
            .andExpect(header().string("Location", JOB))
            .andExpect(jsonPath("$.jobId").value(ID.toString()))
            .andExpect(jsonPath("$.jobType").value("MATRIX_VERIFICATION"))
            .andExpect(jsonPath("$.status").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.length()").value(2));
        verify(jobs).submit(eq(7L), any());
        verifyNoMoreInteractions(jobs);
    }

    @Test
    void cannotSubmitRawContentWithoutFilterAttribute() throws Exception {
        mvc.perform(post(MATRIX).principal(principal).contentType("application/json").content(BODY))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("JOB_OPERATION_FAILED"));
        verifyNoInteractions(jobs);
    }

    @Test
    void returnsSuccessfulMismatchAsAResult() throws Exception {
        when(jobs.findOwned(7L, ID)).thenReturn(of(new JobSnapshot(ID, SUCCEEDED, NOW, NOW, NOW,
            NOW.plusSeconds(300), new MatrixJobResult(TOEPLITZ, 64, 3, false), null)));
        mvc.perform(get(JOB).principal(principal))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("SUCCEEDED"))
            .andExpect(jsonPath("$.result.allMatched").value(false))
            .andExpect(jsonPath("$.result.vectorsVerified").value(3))
            .andExpect(jsonPath("$.error").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.owner").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.handle").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @EnumSource(FailureCode.class)
    void failedSnapshotIsAnAccessibleResource(FailureCode code) throws Exception {
        Instant started = code == FailureCode.QUEUE_TIMEOUT ? null : NOW;
        when(jobs.findOwned(7L, ID)).thenReturn(of(new JobSnapshot(ID, FAILED, NOW, started, NOW,
            NOW.plusSeconds(300), null, code)));
        var result = mvc.perform(get(JOB).principal(principal))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("FAILED"))
            .andExpect(jsonPath("$.error.code").value(code.name()))
            .andExpect(jsonPath("$.error.message").isString())
            .andExpect(jsonPath("$.result").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.failureCode").doesNotHaveJsonPath());
        result.andExpect(started == null ? jsonPath("$.startedAt").doesNotHaveJsonPath()
            : jsonPath("$.startedAt").exists());
    }

    @ParameterizedTest
    @EnumSource(value = io.github.bagpiper1458.cryptoflow.job.JobStatus.class, names = {"QUEUED", "RUNNING", "CANCELLED"})
    void omitsUnavailableFields(io.github.bagpiper1458.cryptoflow.job.JobStatus state) throws Exception {
        boolean cancelled = state == CANCELLED;
        when(jobs.findOwned(7L, ID)).thenReturn(of(new JobSnapshot(ID, state, NOW,
            state == RUNNING ? NOW : null, cancelled ? NOW : null,
            cancelled ? NOW.plusSeconds(300) : null, null, null)));
        var result = mvc.perform(get(JOB).principal(principal))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value(state.name()))
            .andExpect(jsonPath("$.submittedAt").exists())
            .andExpect(jsonPath("$.error").doesNotHaveJsonPath())
            .andExpect(jsonPath("$.result").doesNotHaveJsonPath());
        result.andExpect(state == RUNNING ? jsonPath("$.startedAt").exists()
            : jsonPath("$.startedAt").doesNotHaveJsonPath());
        for (String field : List.of("completedAt", "expiresAt")) {
            result.andExpect(cancelled ? jsonPath("$." + field).exists()
                : jsonPath("$." + field).doesNotHaveJsonPath());
        }
    }

    @ParameterizedTest
    @CsvSource({
        "GLOBAL_CAPACITY,503,JOB_SERVICE_UNAVAILABLE", "ACTIVE_LIMIT,429,JOB_ACTIVE_LIMIT_EXCEEDED",
        "RETAINED_LIMIT,429,JOB_RETAINED_LIMIT_EXCEEDED", "SATURATED,503,JOB_SERVICE_UNAVAILABLE",
        "SHUTDOWN,503,JOB_SERVICE_UNAVAILABLE"
    })
    void translatesEachRejectionWithoutInventingRetryTime(Rejection reason, int statusCode, String code)
            throws Exception {
        var rejected = mock(SubmissionRejected.class);
        when(rejected.reason()).thenReturn(reason);
        when(jobs.submit(eq(7L), any())).thenThrow(rejected);
        mvc.perform(post(MATRIX).principal(principal).requestAttr(JobRequestFilter.BODY, BODY))
            .andExpect(status().is(statusCode))
            .andExpect(jsonPath("$.code").value(code))
            .andExpect(header().doesNotExist("Retry-After"));
    }

    @Test
    void errorsDoNotExposeInternalDetails() throws Exception {
        when(jobs.findOwned(7L, ID)).thenThrow(new IllegalStateException("internal detail"));
        mvc.perform(get(JOB).principal(principal))
            .andExpect(status().isInternalServerError())
            .andExpect(jsonPath("$.code").value("JOB_OPERATION_FAILED"))
            .andExpect(content().string(not(containsString("internal detail"))));
    }

    @Test
    void distinguishesInvalidIdsFromInaccessibleResources() throws Exception {
        mvc.perform(get("/api/v1/jobs/1-1-1-1-1").principal(principal))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        verifyNoInteractions(jobs);
        mvc.perform(get(JOB).principal(principal))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("JOB_NOT_FOUND"));
    }
}
