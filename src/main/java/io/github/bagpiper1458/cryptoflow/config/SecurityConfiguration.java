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
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.access.intercept.AuthorizationFilter;

import tools.jackson.databind.json.JsonMapper;

import io.github.bagpiper1458.cryptoflow.security.SecurityErrorHandler;
import io.github.bagpiper1458.cryptoflow.security.JobGlobalRateLimitFilter;
import io.github.bagpiper1458.cryptoflow.security.JobRateLimiter;
import io.github.bagpiper1458.cryptoflow.security.JobRequestFilter;
import io.github.bagpiper1458.cryptoflow.security.JsonRequestSizeFilter;
import io.github.bagpiper1458.cryptoflow.security.UserJwtAuthenticationConverter;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(
    type = ConditionalOnWebApplication.Type.SERVLET
)
public class SecurityConfiguration {

    @Bean
    public JobRateLimiter jobRateLimiter() {
        return new JobRateLimiter();
    }

    @Bean
    public SecurityErrorHandler securityErrorHandler(
            JsonMapper jsonMapper) {

        return new SecurityErrorHandler(jsonMapper);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JobRateLimiter jobRateLimiter,
            JsonMapper jsonMapper,
            UserJwtAuthenticationConverter jwtConverter,
            SecurityErrorHandler securityErrorHandler)
            throws Exception {

        http
            // Register only in the security chain, never as container filter beans.
            .addFilterBefore(new JobGlobalRateLimitFilter(jobRateLimiter, jsonMapper),
                BearerTokenAuthenticationFilter.class)
            .addFilterAfter(new JobRequestFilter(jobRateLimiter, jsonMapper),
                AuthorizationFilter.class)
            .addFilterAfter(new JsonRequestSizeFilter(jsonMapper), JobRequestFilter.class)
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

                .requestMatchers(JobRequestFilter.SUBMIT, JobRequestFilter.CANCEL,
                    JobRequestFilter.LIST, JobRequestFilter.POLL)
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
