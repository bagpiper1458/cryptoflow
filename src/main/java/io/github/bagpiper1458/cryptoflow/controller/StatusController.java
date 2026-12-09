package io.github.bagpiper1458.cryptoflow.controller;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import io.github.bagpiper1458.cryptoflow.dto.StatusResponse;

/**
 * Provides basic application status information.
 */
@RestController
@RequestMapping("/api/v1/status")
public class StatusController {

    /**
     * Returns the current application status.
     */
    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    public StatusResponse getStatus() {
        return new StatusResponse("CryptoFlow", "UP");
    }
}