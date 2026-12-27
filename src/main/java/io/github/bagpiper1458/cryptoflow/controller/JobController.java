package io.github.bagpiper1458.cryptoflow.controller;

import java.net.URI;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import io.github.bagpiper1458.cryptoflow.dto.job.JobPageResponse;
import io.github.bagpiper1458.cryptoflow.dto.job.JobStatusResponse;
import io.github.bagpiper1458.cryptoflow.dto.job.JobSubmissionResponse;
import io.github.bagpiper1458.cryptoflow.dto.job.MatrixJobRequest;
import io.github.bagpiper1458.cryptoflow.exception.JobApiError.RequestFailure;
import io.github.bagpiper1458.cryptoflow.job.JobListQuery;
import io.github.bagpiper1458.cryptoflow.job.JobService;
import io.github.bagpiper1458.cryptoflow.job.JobService.Cancellation;
import io.github.bagpiper1458.cryptoflow.job.JobStatus;
import io.github.bagpiper1458.cryptoflow.security.JobRequestFilter;
import io.github.bagpiper1458.cryptoflow.validation.MatrixJobRequestParser;

import static io.github.bagpiper1458.cryptoflow.exception.JobApiError.*;

@Tag(name = "Asynchronous Jobs", description = """
    Single-instance, in-memory matrix verification. Restart loses all jobs.
    Terminal outcomes are retained for five minutes. No automatic retries.
    """)
@RestController
@RequestMapping(value = "/api/v1/jobs", produces = MediaType.APPLICATION_JSON_VALUE)
public class JobController {

    private static final Pattern UUID_TEXT = Pattern.compile(
        "(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private final JobService jobs;

    public JobController(JobService jobs) {
        this.jobs = jobs;
    }

    @Operation(summary = "Submit a matrix verification job", description = """
        Compare Naive and Dynamic multiplication using server-defined fixtures.
        UTF-8 JSON only, at most 4096 bytes, no compression or query parameters.
        Supply each field exactly once and use JSON integers. The queue deadline
        is checked at dispatch after 30 seconds. Execution has a cooperative
        30-second deadline. Admission allows 2 active and 32 retained jobs per
        user, with 256 retained globally. Submissions and cancellations share 10 attempts per user
        and 120 globally per rolling minute. Poll the Location URI for status.
        """, requestBody = @RequestBody(required = true, content = @Content(
            mediaType = MediaType.APPLICATION_JSON_VALUE,
            schema = @Schema(implementation = MatrixJobRequest.class))))
    @ApiResponse(responseCode = "202", description = "Accepted for asynchronous verification.",
        content = @Content(schema = @Schema(implementation = JobSubmissionResponse.class)))
    @PostMapping("/matrix")
    public ResponseEntity<JobSubmissionResponse> submit(
            @Parameter(hidden = true) JwtAuthenticationToken principal,
            @Parameter(hidden = true) @RequestAttribute(value = JobRequestFilter.BODY, required = false)
            byte[] body) {
        if (body == null) {
            throw new RequestFailure(JOB_OPERATION_FAILED);
        }
        var command = MatrixJobRequestParser.parse(body);
        UUID id = jobs.submit(Long.parseLong(principal.getToken().getSubject()), command);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
            .location(URI.create("/api/v1/jobs/" + id))
            .cacheControl(CacheControl.noStore())
            .body(new JobSubmissionResponse(id, JobSubmissionResponse.TYPE));
    }

    @Operation(summary = "List owned matrix verification jobs", description = """
        Empty body only. Use at most 256 raw ASCII query characters, with each key
        at most once, no percent encoding, signs or leading zeros. Omit status for
        all states. Across list and detail, poll at most 60 times per user and
        600 times globally per rolling minute. Each request takes a fresh snapshot
        ordered by submittedAt descending, then canonical UUID text descending.
        Offset pages may shift across requests as jobs arrive, change state or expire.
        """, parameters = {
            @Parameter(name = "page", in = ParameterIn.QUERY, description = "Zero-based page index.",
                schema = @Schema(type = "integer", minimum = "0", maximum = "31", defaultValue = "0")),
            @Parameter(name = "size", in = ParameterIn.QUERY, description = "Maximum jobs per page.",
                schema = @Schema(type = "integer", minimum = "1", maximum = "32", defaultValue = "10")),
            @Parameter(name = "status", in = ParameterIn.QUERY, description = "Exact uppercase job status.",
                schema = @Schema(implementation = JobStatus.class))
        })
    @ApiResponse(responseCode = "200", description = "Owned jobs. Out-of-range offsets return an empty list.",
        content = @Content(schema = @Schema(implementation = JobPageResponse.class)))
    @GetMapping
    public ResponseEntity<JobPageResponse> list(
            @Parameter(hidden = true) JwtAuthenticationToken principal,
            @Parameter(hidden = true) @RequestAttribute(value = JobRequestFilter.LIST_QUERY, required = false)
            JobListQuery query) {
        if (query == null) {
            throw new RequestFailure(JOB_OPERATION_FAILED);
        }
        var page = jobs.listOwned(Long.parseLong(principal.getToken().getSubject()), query);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(JobPageResponse.from(page));
    }

    @Operation(summary = "Get a matrix verification job", description = """
        Owner-only lookup. Across list and detail, poll at most 60 times per user and 600 times globally
        per rolling minute. No query parameters. A FAILED job returns HTTP 200
        with a safe error. A comparison mismatch is SUCCEEDED with allMatched false.
        """)
    @ApiResponse(responseCode = "200", description = "Current job snapshot.",
        content = @Content(schema = @Schema(implementation = JobStatusResponse.class)))
    @GetMapping("/{jobId}")
    public ResponseEntity<JobStatusResponse> find(
            @Parameter(hidden = true) JwtAuthenticationToken principal,
            @Parameter(schema = @Schema(type = "string", format = "uuid")) @PathVariable String jobId) {
        var snapshot = jobs.findOwned(Long.parseLong(principal.getToken().getSubject()), parseId(jobId))
            .orElseThrow(() -> new RequestFailure(JOB_NOT_FOUND));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(JobStatusResponse.from(snapshot));
    }

    @Operation(summary = "Cancel a queued matrix verification job", description = """
        Owner-only. No body or query parameters. A queued job can be cancelled only
        while it remains in the executor queue. Dispatch can win even if a previous
        snapshot showed QUEUED. Running jobs are never interrupted by this operation.
        Repeating cancellation of a retained CANCELLED job returns its original
        snapshot without extending retention. Submissions and cancellations share
        10 attempts per user and 120 globally per rolling minute.
        """)
    @ApiResponse(responseCode = "200", description = "Confirmed CANCELLED snapshot.",
        content = @Content(schema = @Schema(implementation = JobStatusResponse.class)))
    @PostMapping("/{jobId}/cancel")
    public ResponseEntity<JobStatusResponse> cancel(
            @Parameter(hidden = true) JwtAuthenticationToken principal,
            @Parameter(schema = @Schema(type = "string", format = "uuid")) @PathVariable String jobId,
            @Parameter(hidden = true) @RequestAttribute(value = JobRequestFilter.CANCEL_VALIDATED, required = false)
            Boolean validated) {
        if (!Boolean.TRUE.equals(validated)) {
            throw new RequestFailure(JOB_OPERATION_FAILED);
        }
        long owner = Long.parseLong(principal.getToken().getSubject());
        return switch (jobs.cancelOwned(owner, parseId(jobId))) {
            case Cancellation.Confirmed confirmed -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(JobStatusResponse.from(confirmed.snapshot()));
            case Cancellation.Refused reason -> throw new RequestFailure(switch (reason) {
                case NOT_FOUND -> JOB_NOT_FOUND;
                case NOT_CANCELLABLE -> JOB_NOT_CANCELLABLE;
                case UNAVAILABLE -> JOB_SERVICE_UNAVAILABLE;
                case OPERATION_FAILED -> JOB_OPERATION_FAILED;
            });
        };
    }

    private static UUID parseId(String jobId) {
        if (!UUID_TEXT.matcher(jobId).matches()) {
            throw new RequestFailure(VALIDATION_FAILED);
        }
        return UUID.fromString(jobId);
    }
}
