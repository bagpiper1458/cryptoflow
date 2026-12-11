package io.github.bagpiper1458.cryptoflow.controller;

import java.security.Principal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

import io.github.bagpiper1458.cryptoflow.dto.user.UserProfileResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationHistoryResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.OperationStatisticsResponse;
import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;

import io.github.bagpiper1458.cryptoflow.service.UserQueryService;

/**
 * Provides authenticated user profile, operation history,
 * and operation statistics endpoints.
 */
@Tag(
    name = "User Dashboard",
    description = """
        Personal profile, operation history,
        pagination, and cryptographic statistics.
        """
)
@RestController
@RequestMapping(
    value = "/api/v1",
    produces = MediaType.APPLICATION_JSON_VALUE
)
public class UserQueryController {

    private final UserQueryService userQueryService;

    public UserQueryController(
            UserQueryService userQueryService) {

        this.userQueryService = userQueryService;
    }

    @Operation(
        summary = "Get current user profile",
        description = """
            Returns the profile of the authenticated user.

            User identity is derived from the validated JWT.

            Passwords and password hashes are never
            included in the response.
            """
    )
    @ApiResponse(
        responseCode = "200",
        description = "User profile retrieved successfully",
        content = @Content(
            mediaType = MediaType.APPLICATION_JSON_VALUE,
            schema = @Schema(
                implementation = UserProfileResponse.class
            )
        )
    )
    @GetMapping("/users/me")
    public ResponseEntity<?> getProfile(
            Principal principal) {

        long userId = Long.parseLong(principal.getName());

        var profile = userQueryService.getProfile(userId);

        if (profile.isEmpty()) {

            return ResponseEntity
                .status(HttpStatus.UNAUTHORIZED)
                .header(
                    HttpHeaders.WWW_AUTHENTICATE,
                    "Bearer error=\"invalid_token\""
                )
                .cacheControl(CacheControl.noStore())
                .body(new ApiErrorResponse(
                    "UNAUTHORIZED",
                    "Authentication is required or the access token is invalid."
                ));
        }

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(profile.get());
    }

    @Operation(
        summary = "Get personal operation history",
        description = """
            Returns paginated cryptographic operations
            belonging to the authenticated user.

            Operations are sorted by creation time
            in descending order, followed by ID in
            descending order.

            Anonymous operations and operations owned
            by other users are excluded.

            Only operation metadata is returned.
            Cryptographic keys and input data are
            never included.
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "Operation history retrieved successfully",
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = OperationHistoryResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "400",
            description = "Invalid pagination parameters",
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        )
    })
    @GetMapping("/crypto/operations")
    public ResponseEntity<OperationHistoryResponse>
            getOperationHistory(

                Principal principal,

                @Parameter(
                    description = "Zero-based page index",
                    example = "0"
                )
                @RequestParam(
                    name = "page",
                    defaultValue = "0"
                )
                @Min(0)
                @Max(10000)
                int page,

                @Parameter(
                    description = "Maximum number of operations per page",
                    example = "20"
                )
                @RequestParam(
                    name = "size",
                    defaultValue = "20"
                )
                @Min(1)
                @Max(100)
                int size) {

        long userId = Long.parseLong(principal.getName());

        OperationHistoryResponse response =
            userQueryService.getOperationHistory(
                userId,
                page,
                size
            );

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(response);
    }

    @Operation(
        summary = "Get personal operation statistics",
        description = """
            Returns the total number of successful
            cryptographic operations performed by
            the authenticated user.

            Includes separate encryption and decryption
            counts.

            Operations owned by other users and legacy
            anonymous operations are excluded.
            """
    )
    @ApiResponse(
        responseCode = "200",
        description = "Operation statistics retrieved successfully",
        content = @Content(
            mediaType = MediaType.APPLICATION_JSON_VALUE,
            schema = @Schema(
                implementation = OperationStatisticsResponse.class
            )
        )
    )
    @GetMapping("/crypto/statistics")
    public ResponseEntity<OperationStatisticsResponse>
            getStatistics(Principal principal) {

        long userId = Long.parseLong(principal.getName());

        OperationStatisticsResponse response =
            userQueryService.getStatistics(userId);

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(response);
    }

    @ExceptionHandler({
        HandlerMethodValidationException.class,
        MethodArgumentTypeMismatchException.class
    })
    public ResponseEntity<ApiErrorResponse>
            handleInvalidQueryParameters(Exception exception) {

        return ResponseEntity.badRequest()
            .cacheControl(CacheControl.noStore())
            .body(new ApiErrorResponse(
                "VALIDATION_FAILED",
                "Invalid query parameters."
            ));
    }
}