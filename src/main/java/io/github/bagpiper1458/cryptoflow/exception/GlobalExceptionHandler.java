package io.github.bagpiper1458.cryptoflow.exception;

import java.security.GeneralSecurityException;

import javax.crypto.AEADBadTagException;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import io.github.bagpiper1458.cryptoflow.controller.CryptoController;
import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;

import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
/**
 * Centralizes exception handling for cryptographic REST APIs.
 *
 * Error responses must not expose sensitive input values
 * or internal cryptographic implementation details.
 */
@RestControllerAdvice(assignableTypes = CryptoController.class)
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidCryptoInputException.class)
    public ResponseEntity<ApiErrorResponse> handleInvalidCryptoInput() {

        return buildError(
            HttpStatus.BAD_REQUEST,
            "INVALID_CRYPTO_INPUT",
            "Invalid cryptographic input."
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiErrorResponse> handleValidationFailure() {

        return buildError(
            HttpStatus.BAD_REQUEST,
            "VALIDATION_FAILED",
            "Request validation failed."
        );
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> handleMalformedRequest() {

        return buildError(
            HttpStatus.BAD_REQUEST,
            "MALFORMED_REQUEST",
            "Invalid or unreadable request body."
        );
    }

    @ExceptionHandler(AEADBadTagException.class)
    public ResponseEntity<ApiErrorResponse> handleAuthenticationFailure() {

        return buildError(
            HttpStatus.BAD_REQUEST,
            "DECRYPTION_FAILED",
            "Decryption authentication failed."
        );
    }

    @ExceptionHandler(GeneralSecurityException.class)
    public ResponseEntity<ApiErrorResponse> handleCryptographicFailure() {

        return buildError(
            HttpStatus.INTERNAL_SERVER_ERROR,
            "CRYPTO_OPERATION_FAILED",
            "Unable to complete the cryptographic operation."
        );
    }

    private static ResponseEntity<ApiErrorResponse> buildError(
        HttpStatus status,
        String code,
        String message
    ) {

        return ResponseEntity
            .status(status)
            .cacheControl(CacheControl.noStore())
            .body(new ApiErrorResponse(code, message));
    }

    @ExceptionHandler({
        DataAccessException.class,
        TransactionException.class
    })
    public ResponseEntity<ApiErrorResponse> handlePersistenceFailure(
            RuntimeException exception) {

        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .cacheControl(CacheControl.noStore())
            .body(new ApiErrorResponse(
                "CRYPTO_OPERATION_FAILED",
                "Unable to complete the cryptographic operation."
            ));
    }
}