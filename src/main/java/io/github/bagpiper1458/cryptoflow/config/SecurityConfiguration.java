package io.github.bagpiper1458.cryptoflow.config;

import jakarta.servlet.DispatcherType;

import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.security.SecurityErrorHandler;
import io.github.bagpiper1458.cryptoflow.security.UserJwtAuthenticationConverter;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(
    type = ConditionalOnWebApplication.Type.SERVLET
)
public class SecurityConfiguration {

    @Bean
    public SecurityErrorHandler securityErrorHandler(
            JsonMapper jsonMapper) {

        return new SecurityErrorHandler(jsonMapper);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            UserJwtAuthenticationConverter jwtConverter,
            SecurityErrorHandler securityErrorHandler)
            throws Exception {

        http
            .csrf(AbstractHttpConfigurer::disable)

            .sessionManagement(session ->
                session.sessionCreationPolicy(
                    SessionCreationPolicy.STATELESS
                )
            )

            .formLogin(AbstractHttpConfigurer::disable)
            .httpBasic(AbstractHttpConfigurer::disable)
            .logout(AbstractHttpConfigurer::disable)
            .requestCache(AbstractHttpConfigurer::disable)

            .authorizeHttpRequests(auth -> auth

                .dispatcherTypeMatchers(DispatcherType.ERROR)
                .permitAll()

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/status",
                    "/swagger-ui.html",
                    "/swagger-ui/**",
                    "/v3/api-docs",
                    "/v3/api-docs.yaml",
                    "/v3/api-docs/**"
                )
                .permitAll()

                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/auth/register",
                    "/api/v1/auth/login"
                )
                .permitAll()

                .requestMatchers(
                    "/api/v1/crypto/encrypt",
                    "/api/v1/crypto/decrypt"
                )
                .authenticated()

                .requestMatchers(
                    HttpMethod.GET,
                    "/api/v1/users/me",
                    "/api/v1/crypto/operations",
                    "/api/v1/crypto/statistics"
                )
                .authenticated()

                .anyRequest()
                .denyAll()
            )

            .exceptionHandling(exception -> exception
                .authenticationEntryPoint(
                    securityErrorHandler
                )
                .accessDeniedHandler(
                    securityErrorHandler
                )
            )

            .oauth2ResourceServer(oauth2 -> oauth2

                .authenticationEntryPoint(
                    securityErrorHandler
                )

                .accessDeniedHandler(
                    securityErrorHandler
                )

                .jwt(jwt ->
                    jwt.jwtAuthenticationConverter(
                        jwtConverter
                    )
                )
            );

        return http.build();
    }
}