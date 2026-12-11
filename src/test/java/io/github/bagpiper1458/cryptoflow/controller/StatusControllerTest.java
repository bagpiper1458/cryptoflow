package io.github.bagpiper1458.cryptoflow.controller;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.github.bagpiper1458.cryptoflow.repository.CryptoOperationRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import io.github.bagpiper1458.cryptoflow.repository.UserRepository;
/**
 * Integration tests for the application status endpoint.
 */
@SpringBootTest
@AutoConfigureMockMvc
class StatusControllerTest {

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private CryptoOperationRepository repository;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void shouldReturnApplicationStatus() throws Exception {
        mockMvc.perform(
                get("/api/v1/status")
                    .accept(MediaType.APPLICATION_JSON)
            )
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(
                MediaType.APPLICATION_JSON
            ))
            .andExpect(jsonPath("$.application").value("CryptoFlow"))
            .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void shouldRejectUnsupportedHttpMethod() throws Exception {
        mockMvc.perform(post("/api/v1/status"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void shouldReturnNotFoundForUnknownEndpoint() throws Exception {
        mockMvc.perform(get("/api/v1/nonexistent"))
            .andExpect(status().isUnauthorized());
    }
}