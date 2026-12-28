package io.github.bagpiper1458.cryptoflow.exception;

import io.github.bagpiper1458.cryptoflow.controller.AuthController;
import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;

import org.springframework.dao.DataAccessException;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.oauth2.jwt.JwtEncodingException;
import org.springframework.transaction.TransactionException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = AuthController.class)
public class AuthExceptionHandler {

    @ExceptionHandler(AuthenticationCapacityExceededException.class)
    public ResponseEntity<ApiErrorResponse> handleCapacityExceeded() {
        return error(
            HttpStatus.SERVICE_UNAVAILABLE,
            "AUTH_SERVICE_UNAVAILABLE",
            "The authentication service is temporarily unavailable. Please try again later."
        );
    }

    @ExceptionHandler(DuplicateUsernameException.class)
    public ResponseEntity<ApiErrorResponse> handleDuplicateUsername(
            DuplicateUsernameException exception) {

        return error(
            HttpStatus.CONFLICT,
            "USERNAME_ALREADY_EXISTS",
            "Username already exists."
        );
    }

    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidCredentials(
            InvalidCredentialsException exception) {

        return error(
            HttpStatus.UNAUTHORIZED,
            "INVALID_CREDENTIALS",
            "Invalid username or password."
        );
    }

    @ExceptionHandler({
        InvalidRegistrationException.class,
        MethodArgumentNotValidException.class
    })
    public ResponseEntity<ApiErrorResponse> handleValidationFailure(
            Exception exception) {

        return error(
            HttpStatus.BAD_REQUEST,
            "VALIDATION_FAILED",
            "Invalid authentication input."
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleMalformedRequest(
            HttpMessageNotReadableException exception) {

        return error(
            HttpStatus.BAD_REQUEST,
            "MALFORMED_REQUEST",
            "Invalid or unreadable request body."
        );
    }

    @ExceptionHandler({
        DataAccessException.class,
        TransactionException.class,
        JwtEncodingException.class
    })
    public ResponseEntity<ApiErrorResponse> handleAuthenticationFailure(
            RuntimeException exception) {

        return error(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "AUTH_OPERATION_FAILED",
            "Unable to complete the authentication operation."
        );
    }

    private ResponseEntity<ApiErrorResponse> error(
            HttpStatus status,
            String code,
            String message) {

        return ResponseEntity
            .status(status)
            .cacheControl(CacheControl.noStore())
            .body(new ApiErrorResponse(code, message));
    }
}
