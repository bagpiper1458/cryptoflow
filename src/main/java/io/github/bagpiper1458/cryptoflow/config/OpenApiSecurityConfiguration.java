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

            List<Operation> protectedOperations = List.of(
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