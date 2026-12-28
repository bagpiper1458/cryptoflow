package io.github.bagpiper1458.cryptoflow.config;

import io.github.bagpiper1458.cryptoflow.service.PasswordWorkLimiter;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@EnableConfigurationProperties(AuthenticationResourceProperties.class)
public class PasswordConfiguration {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public PasswordWorkLimiter passwordWorkLimiter(
            PasswordEncoder encoder, AuthenticationResourceProperties properties) {
        return new PasswordWorkLimiter(encoder, properties);
    }
}
