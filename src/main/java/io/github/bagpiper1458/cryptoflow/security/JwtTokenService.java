package io.github.bagpiper1458.cryptoflow.security;

import io.github.bagpiper1458.cryptoflow.config.JwtConfiguration;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class JwtTokenService {

    private final JwtEncoder jwtEncoder;

    public JwtTokenService(JwtEncoder jwtEncoder) {
        this.jwtEncoder = Objects.requireNonNull(jwtEncoder);
    }

    public String generateAccessToken(Long userId) {

        if (userId == null || userId <= 0) {
            throw new IllegalArgumentException(
                "Invalid user ID."
            );
        }

        Instant now = Instant.now();

        Instant expiresAt = now.plusSeconds(
            JwtConfiguration.ACCESS_TOKEN_TTL_SECONDS
        );

        JwtClaimsSet claims = JwtClaimsSet.builder()
            .issuer(JwtConfiguration.ISSUER)
            .subject(userId.toString())
            .audience(List.of(JwtConfiguration.AUDIENCE))
            .issuedAt(now)
            .expiresAt(expiresAt)
            .id(UUID.randomUUID().toString())
            .build();

        JwsHeader header = JwsHeader
            .with(MacAlgorithm.HS256)
            .type("JWT")
            .build();

        return jwtEncoder.encode(
            JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }
}