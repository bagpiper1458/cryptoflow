package io.github.bagpiper1458.cryptoflow.config;

import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

/**
 * Documents JWT bearer authentication and shared
 * security error responses for protected REST APIs.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiSecurityConfiguration {

    private static final String BEARER_AUTH =
        "bearerAuth";

    private static final String ERROR_SCHEMA_REF =
        "#/components/schemas/ApiErrorResponse";

    @Bean
    public OpenApiCustomizer securityOpenApiCustomizer() {

        return openApi -> {

            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }

            openApi.getComponents().addSecuritySchemes(
                BEARER_AUTH,
                new SecurityScheme()
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT")
                    .description("""
                        Enter the access token returned by
                        POST /api/v1/auth/login.

                        Do not include the Bearer prefix.
                        """)
            );

            // Swagger annotation allowableValues are strings. Clients must send JSON integers.
            var dimension = new IntegerSchema();
            dimension.setEnum(List.of(64, 128, 256, 512));
            openApi.getComponents().getSchemas().get("MatrixJobRequest")
                .addProperty("dimension", dimension);

            Operation submit = openApi.getPaths().get("/api/v1/jobs/matrix").getPost();
            Operation list = openApi.getPaths().get("/api/v1/jobs").getGet();
            Operation poll = openApi.getPaths().get("/api/v1/jobs/{jobId}").getGet();
            Operation cancel = openApi.getPaths().get("/api/v1/jobs/{jobId}/cancel").getPost();
            documentJobOperation(submit, JobOperation.SUBMIT);
            documentJobOperation(list, JobOperation.LIST);
            documentJobOperation(poll, JobOperation.DETAIL);
            documentJobOperation(cancel, JobOperation.CANCEL);

            List<Operation> protectedOperations = List.of(
                submit, list, poll, cancel,
                openApi.getPaths()
                    .get("/api/v1/crypto/encrypt")
                    .getPost(),

                openApi.getPaths()
                    .get("/api/v1/crypto/decrypt")
                    .getPost(),

                openApi.getPaths()
                    .get("/api/v1/users/me")
                    .getGet(),

                openApi.getPaths()
                    .get("/api/v1/crypto/operations")
                    .getGet(),

                openApi.getPaths()
                    .get("/api/v1/crypto/statistics")
                    .getGet()
            );

            protectedOperations.forEach(
                this::documentProtectedOperation
            );
        };
    }

    private enum JobOperation { SUBMIT, LIST, DETAIL, CANCEL }

    private void documentJobOperation(Operation operation, JobOperation kind) {
        boolean submission = kind == JobOperation.SUBMIT;
        ApiResponses responses = operation.getResponses();
        ApiResponse success = responses.get(submission ? "202" : "200");
        success.addHeaderObject("Cache-Control", new Header().schema(new StringSchema().example("no-store")));
        if (submission) {
            success.addHeaderObject("Location", new Header().description("Owner-only job resource URI.")
                .schema(new StringSchema().format("uri-reference")));
            responses.addApiResponse("413", errorResponse("JOB_REQUEST_TOO_LARGE. Maximum 4096 bytes."));
        }
        if (kind == JobOperation.DETAIL || kind == JobOperation.CANCEL) {
            responses.addApiResponse("404", errorResponse("JOB_NOT_FOUND. Unknown, expired or not owned."));
        }
        if (kind == JobOperation.CANCEL) {
            responses.addApiResponse("409", errorResponse(
                "JOB_NOT_CANCELLABLE. Already dispatched, completed or cancellation not yet confirmed."));
        }
        responses.addApiResponse("400", errorResponse(submission
            ? "VALIDATION_FAILED or MALFORMED_REQUEST." : "VALIDATION_FAILED."));
        responses.addApiResponse("415", errorResponse("JOB_UNSUPPORTED_MEDIA_TYPE."));
        responses.addApiResponse("429", errorResponse(submission
            ? "JOB_RATE_LIMIT_EXCEEDED, JOB_ACTIVE_LIMIT_EXCEEDED or JOB_RETAINED_LIMIT_EXCEEDED."
            : "JOB_RATE_LIMIT_EXCEEDED.")
            .addHeaderObject("Retry-After", new Header().description(
                "Whole seconds until the rate window allows another attempt. Only for rate limits.")
                .schema(new IntegerSchema().minimum(java.math.BigDecimal.ONE))));
        responses.addApiResponse("500", errorResponse("JOB_OPERATION_FAILED."));
        responses.addApiResponse("503", errorResponse("JOB_SERVICE_UNAVAILABLE. Capacity or shutdown."));
    }

    private void documentProtectedOperation(
            Operation operation) {

        operation.setSecurity(
            List.of(
                new SecurityRequirement()
                    .addList(BEARER_AUTH)
            )
        );

        if (operation.getResponses() == null) {
            operation.setResponses(new ApiResponses());
        }

        ApiResponses responses = operation.getResponses();

        responses.addApiResponse(
            "401",
            securityErrorResponse(
                """
                Authentication is required, or the access
                token is invalid, expired, or associated
                with a nonexistent user.

                Error code: UNAUTHORIZED
                """,
                "Bearer or Bearer error=\"invalid_token\""
            )
        );

        responses.addApiResponse(
            "403",
            securityErrorResponse(
                """
                Access to the requested resource is denied
                by the authorization policy.

                Error code: FORBIDDEN
                """,
                "Bearer"
            )
        );

        ApiResponse badRequest = responses.get("400");

        if (badRequest == null) {

            responses.addApiResponse(
                "400",
                errorResponse("""
                    Invalid authentication request.

                    Error code:
                    INVALID_AUTHENTICATION_REQUEST
                    """)
            );

        } else {

            badRequest.setDescription(
                badRequest.getDescription() + """


                    Malformed authentication requests may
                    also return:
                    INVALID_AUTHENTICATION_REQUEST
                    """
            );
        }
    }

    private ApiResponse errorResponse(
            String description) {

        return new ApiResponse()
            .description(description)
            .content(
                new Content().addMediaType(
                    "application/json",
                    new MediaType().schema(
                        new Schema<>()
                            .$ref(ERROR_SCHEMA_REF)
                    )
                )
            )
            .addHeaderObject(
                "Cache-Control",
                new Header()
                    .description(
                        "Prevents caching of error responses."
                    )
                    .schema(
                        new StringSchema()
                            .example("no-store")
                    )
            );
    }

    private ApiResponse securityErrorResponse(
            String description,
            String challengeDescription) {

        return errorResponse(description)
            .addHeaderObject(
                "WWW-Authenticate",
                new Header()
                    .description(challengeDescription)
                    .schema(new StringSchema())
            );
    }
}
