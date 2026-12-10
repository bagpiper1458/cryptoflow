package io.github.bagpiper1458.cryptoflow.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.bagpiper1458.cryptoflow.dto.StatusResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Provides basic application status information.
 */
@Tag(
    name = "Application Status",
    description = "Application availability and status information"
)
@RestController
@RequestMapping("/api/v1/status")
public class StatusController {

    /**
     * Returns the current application status.
     */
    @Operation(
    summary = "Get application status",
    description = """
        Returns the application name and current status.
        This endpoint provides a lightweight availability check.
        """
    )
    @ApiResponse(
        responseCode = "200",
        description = "Application status retrieved successfully",
        useReturnTypeSchema = true
    )
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public StatusResponse getStatus() {
        return new StatusResponse("CryptoFlow", "UP");
    }
}