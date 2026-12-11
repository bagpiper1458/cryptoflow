package io.github.bagpiper1458.cryptoflow.config;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;

import org.testcontainers.mariadb.MariaDBContainer;

@TestConfiguration(proxyBeanMethods = false)
public class MariaDbTestConfiguration {

    @Bean
    @ServiceConnection
    public MariaDBContainer mariaDbContainer() {
        return new MariaDBContainer("mariadb:11.4")
            .withDatabaseName("cryptoflow_test")
            .withUsername("cryptoflow_test")
            .withPassword("test-password");
    }
}