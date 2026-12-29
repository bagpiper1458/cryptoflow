package io.github.bagpiper1458.cryptoflow.controller;

import io.github.bagpiper1458.cryptoflow.dto.auth.LoginRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.LoginResponse;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterRequest;
import io.github.bagpiper1458.cryptoflow.dto.auth.RegisterResponse;
import io.github.bagpiper1458.cryptoflow.service.AuthService;
import io.github.bagpiper1458.cryptoflow.service.LoginService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;

import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;
import io.github.bagpiper1458.cryptoflow.security.JsonRequestSizeFilter;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(
    name = "Authentication",
    description = "User registration and JWT-based authentication."
)
@ApiResponses({
    @ApiResponse(
        responseCode = "413",
        description = "REQUEST_TOO_LARGE. Maximum JSON body: "
            + JsonRequestSizeFilter.MAX_AUTH_BODY_BYTES + " bytes including whitespace and escapes. "
            + "Applies to application size checks after security. Transport errors may be handled by the container.",
        headers = @Header(name = "Cache-Control", schema = @Schema(type = "string", example = "no-store")),
        content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
            schema = @Schema(implementation = ApiErrorResponse.class))
    ),
    @ApiResponse(
        responseCode = "415",
        description = "UNSUPPORTED_REQUEST_MEDIA_TYPE for explicit application rejection of unsupported media "
            + "or content encoding. Omit Content-Encoding or use identity. Framework responses may differ.",
        headers = @Header(name = "Cache-Control", schema = @Schema(type = "string", example = "no-store")),
        content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
            schema = @Schema(implementation = ApiErrorResponse.class))
    )
})
@RestController
@RequestMapping(
    value = "/api/v1/auth",
    consumes = MediaType.APPLICATION_JSON_VALUE,
    produces = MediaType.APPLICATION_JSON_VALUE
)
public class AuthController {

    private final AuthService authService;
    private final LoginService loginService;

    public AuthController(
            AuthService authService,
            LoginService loginService) {

        this.authService = authService;
        this.loginService = loginService;
    }

    @Operation(
        summary = "Register a new user",
        description = """
            Creates a new CryptoFlow user account.

            Usernames are case-insensitive and normalized
            to lowercase.

            Passwords must contain at least 15 characters
            and must not exceed 72 UTF-8 bytes.

            Passwords are hashed using BCrypt before
            being stored.

            The response does not contain the password
            or password hash.
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "201",
            description = "User registered successfully",
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = RegisterResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "400",
            description = "Invalid registration request",
            content = @Content(
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "409",
            description = "Username already exists",
            content = @Content(
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "500",
            description = "Registration operation failed",
            content = @Content(
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "503",
            description = "AUTH_SERVICE_UNAVAILABLE. Password processing is temporarily at capacity.",
            headers = @Header(name = "Cache-Control", schema = @Schema(type = "string", example = "no-store")),
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        )
    })

    @PostMapping("/register")
    public ResponseEntity<RegisterResponse> register(
            @Valid @RequestBody RegisterRequest request) {

        RegisterResponse response =
            authService.register(request);

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .cacheControl(CacheControl.noStore())
            .body(response);
    }

    @Operation(
        summary = "Log in and obtain an access token",
        description = """
            Authenticates a user using a username and password.

            Returns a signed JWT access token with
            a lifetime of 900 seconds.

            Use the returned access token to authorize
            requests to protected CryptoFlow APIs.

            Unknown usernames and incorrect passwords
            produce the same generic authentication error.
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "Authentication successful",
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = LoginResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "400",
            description = "Invalid login request",
            content = @Content(
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "401",
            description = "Invalid username or password",
            content = @Content(
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "500",
            description = "Authentication operation failed",
            content = @Content(
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "503",
            description = "AUTH_SERVICE_UNAVAILABLE. Password processing is temporarily at capacity.",
            headers = @Header(name = "Cache-Control", schema = @Schema(type = "string", example = "no-store")),
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(implementation = ApiErrorResponse.class)
            )
        )
    })

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request) {

        LoginResponse response =
            loginService.login(request);

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(response);
    }
}
