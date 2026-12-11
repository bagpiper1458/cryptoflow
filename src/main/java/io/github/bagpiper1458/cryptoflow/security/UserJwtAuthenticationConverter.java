package io.github.bagpiper1458.cryptoflow.security;

import io.github.bagpiper1458.cryptoflow.repository.UserRepository;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.stereotype.Component;

@Component
public class UserJwtAuthenticationConverter
        implements Converter<Jwt, AbstractAuthenticationToken> {

    private final UserRepository userRepository;

    private final JwtAuthenticationConverter delegate =
        new JwtAuthenticationConverter();

    public UserJwtAuthenticationConverter(
            UserRepository userRepository) {

        this.userRepository = userRepository;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {

        Long userId = Long.parseLong(jwt.getSubject());

        if (!userRepository.existsById(userId)) {
            throw new InvalidBearerTokenException(
                "Invalid access token."
            );
        }

        return delegate.convert(jwt);
    }
}