package io.github.bagpiper1458.cryptoflow.exception;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;

/** Shared safe responses for the security filters and MVC. */
public enum JobApiError {
    VALIDATION_FAILED(400, "Invalid job request."),
    MALFORMED_REQUEST(400, "Invalid or unreadable request body."),
    JOB_NOT_FOUND(404, "The requested job was not found."),
    JOB_NOT_CANCELLABLE(409, "The job cannot be cancelled."),
    JOB_REQUEST_TOO_LARGE(413, "The job request exceeds 4096 bytes."),
    JOB_UNSUPPORTED_MEDIA_TYPE(415, "Unsupported request media type or encoding."),
    JOB_RATE_LIMIT_EXCEEDED(429, "Too many job requests. Please try again later."),
    JOB_ACTIVE_LIMIT_EXCEEDED(429, "The active job limit has been reached."),
    JOB_RETAINED_LIMIT_EXCEEDED(429, "The retained job limit has been reached."),
    JOB_SERVICE_UNAVAILABLE(503, "The job service is temporarily unavailable."),
    JOB_OPERATION_FAILED(500, "Unable to process the job request.");

    private final int status;
    private final ApiErrorResponse body;

    JobApiError(int status, String message) {
        this.status = status;
        this.body = new ApiErrorResponse(name(), message);
    }

    public ResponseEntity<ApiErrorResponse> response() {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
            .contentType(MediaType.APPLICATION_JSON).body(body);
    }

    public void write(HttpServletResponse response, JsonMapper mapper) throws IOException {
        response.setStatus(status);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(mapper.writeValueAsString(body));
    }

    public static final class RequestFailure extends RuntimeException {
        final JobApiError error;

        public RequestFailure(JobApiError error) {
            super(error.name());
            this.error = error;
        }
    }
}
