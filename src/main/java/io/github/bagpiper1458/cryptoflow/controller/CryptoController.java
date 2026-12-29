package io.github.bagpiper1458.cryptoflow.controller;

import java.security.GeneralSecurityException;
import java.security.Principal;
import java.util.Base64;

import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.EncryptResponse;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptRequest;
import io.github.bagpiper1458.cryptoflow.dto.crypto.DecryptResponse;
import io.github.bagpiper1458.cryptoflow.dto.error.ApiErrorResponse;
import io.github.bagpiper1458.cryptoflow.security.JsonRequestSizeFilter;
import io.github.bagpiper1458.cryptoflow.service.CryptoService;
import io.github.bagpiper1458.cryptoflow.validation.CryptoInputDecoder;

/**
 * Provides REST endpoints for authenticated encryption
 * and decryption using AES-128-GCM.
 */
@Tag(
    name = "Cryptographic Operations",
    description = """
        AES-128-GCM authenticated encryption and decryption
        using Base64-encoded binary data.
        """
)
@ApiResponses({
    @ApiResponse(
        responseCode = "413",
        description = "REQUEST_TOO_LARGE. Maximum JSON body: "
            + JsonRequestSizeFilter.MAX_CRYPTO_BODY_BYTES + " bytes including whitespace and escapes. "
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
    value = "/api/v1/crypto",
    consumes = MediaType.APPLICATION_JSON_VALUE,
    produces = MediaType.APPLICATION_JSON_VALUE
)
public class CryptoController {

    private final CryptoService cryptoService;

    public CryptoController(CryptoService cryptoService) {
        this.cryptoService = cryptoService;
    }

    @Operation(
        summary = "Encrypt plaintext",
        description = """
            Encrypts arbitrary binary data using AES-128-GCM.

            The client supplies a 128-bit cryptographic key,
            plaintext, and additional authenticated data (AAD).

            A random 96-bit nonce is generated for each operation.

            The returned payload contains the nonce, ciphertext,
            and 128-bit authentication tag.

            All inputs and outputs use Base64 encoding.
            Empty plaintext and AAD are supported.
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "Encryption completed successfully",
            headers = @Header(
                name = "Cache-Control",
                description = "Prevents caching of cryptographic responses",
                schema = @Schema(
                    type = "string",
                    example = "no-store"
                )
            ),
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = EncryptResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "400",
            description = """
                Invalid request.

                Possible error codes:
                - INVALID_CRYPTO_INPUT
                - VALIDATION_FAILED
                - MALFORMED_REQUEST
                """,
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "500",
            description = """
                Cryptographic operation failed.

                Error code: CRYPTO_OPERATION_FAILED
                """,
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        )
    })
    @PostMapping("/encrypt")
    public ResponseEntity<EncryptResponse> encrypt(
        @Valid @RequestBody EncryptRequest request,
        Principal principal
    ) throws GeneralSecurityException {

        long userId = Long.parseLong(principal.getName());

        byte[] key = CryptoInputDecoder.decodeKey(
            request.keyBase64()
        );

        byte[] plaintext = CryptoInputDecoder.decodePlaintext(
            request.plaintextBase64()
        );

        byte[] aad = CryptoInputDecoder.decodeAad(
            request.aadBase64()
        );

        byte[] payload = cryptoService.encrypt(
            userId, key, plaintext, aad
        );

        String payloadBase64 = Base64.getEncoder()
            .encodeToString(payload);

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new EncryptResponse(payloadBase64));
    }

    @Operation(
        summary = "Decrypt authenticated payload",
        description = """
            Decrypts an AES-128-GCM encrypted payload.

            The client must provide the original cryptographic
            key and additional authenticated data (AAD).

            The authentication tag is verified before plaintext
            is returned.

            Incorrect keys, incorrect AAD, and tampered payloads
            are rejected without returning plaintext.

            All inputs and outputs use Base64 encoding.
            """
    )
    @ApiResponses({
        @ApiResponse(
            responseCode = "200",
            description = "Decryption completed successfully",
            headers = @Header(
                name = "Cache-Control",
                description = "Prevents caching of cryptographic responses",
                schema = @Schema(
                    type = "string",
                    example = "no-store"
                )
            ),
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = DecryptResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "400",
            description = """
                Invalid request or authentication failure.

                Possible error codes:
                - INVALID_CRYPTO_INPUT
                - VALIDATION_FAILED
                - MALFORMED_REQUEST
                - DECRYPTION_FAILED
                """,
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        ),
        @ApiResponse(
            responseCode = "500",
            description = """
                Cryptographic operation failed.

                Error code: CRYPTO_OPERATION_FAILED
                """,
            content = @Content(
                mediaType = MediaType.APPLICATION_JSON_VALUE,
                schema = @Schema(
                    implementation = ApiErrorResponse.class
                )
            )
        )
    })
    @PostMapping("/decrypt")
    public ResponseEntity<DecryptResponse> decrypt(
        @Valid @RequestBody DecryptRequest request,
        Principal principal
    ) throws GeneralSecurityException {

        long userId = Long.parseLong(principal.getName());

        byte[] key = CryptoInputDecoder.decodeKey(
            request.keyBase64()
        );

        byte[] payload = CryptoInputDecoder.decodePayload(
            request.payloadBase64()
        );

        byte[] aad = CryptoInputDecoder.decodeAad(
            request.aadBase64()
        );

        byte[] plaintext = cryptoService.decrypt(
            userId, key, payload, aad
        );

        String plaintextBase64 = Base64.getEncoder()
            .encodeToString(plaintext);

        return ResponseEntity.ok()
            .cacheControl(CacheControl.noStore())
            .body(new DecryptResponse(plaintextBase64));
    }
}
