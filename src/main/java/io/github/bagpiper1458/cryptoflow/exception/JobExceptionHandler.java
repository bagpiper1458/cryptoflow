package io.github.bagpiper1458.cryptoflow.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.swagger.v3.oas.annotations.Hidden;

import io.github.bagpiper1458.cryptoflow.controller.JobController;
import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;
import io.github.bagpiper1458.cryptoflow.job.JobService.SubmissionRejected;

import static io.github.bagpiper1458.cryptoflow.exception.JobApiError.*;

@Hidden
@RestControllerAdvice(assignableTypes = JobController.class)
public class JobExceptionHandler {

    @ExceptionHandler(RequestFailure.class)
    public ResponseEntity<ApiErrorResponse> invalid(RequestFailure failure) {
        return failure.error.response();
    }

    @ExceptionHandler(SubmissionRejected.class)
    public ResponseEntity<ApiErrorResponse> rejected(SubmissionRejected rejection) {
        var error = switch (rejection.reason()) {
            case ACTIVE_LIMIT -> JOB_ACTIVE_LIMIT_EXCEEDED;
            case RETAINED_LIMIT -> JOB_RETAINED_LIMIT_EXCEEDED;
            case GLOBAL_CAPACITY, SATURATED, SHUTDOWN -> JOB_SERVICE_UNAVAILABLE;
        };
        return error.response();
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiErrorResponse> unexpected() {
        return JOB_OPERATION_FAILED.response();
    }
}
