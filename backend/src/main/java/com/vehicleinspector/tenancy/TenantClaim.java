package com.vehicleinspector.tenancy;

import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Refuses a token that does not name exactly one tenant. Part of the login check. */
@Component
class TenantClaim implements OAuth2TokenValidator<Jwt> {

    @Override
    public OAuth2TokenValidatorResult validate(Jwt token) {
        return read(token).isPresent()
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(
                        new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN));
    }

    static Optional<UUID> read(Jwt token) {
        // Not getClaimAsString, which would turn a list into text.
        if (token.getClaims().get("tenant_id") instanceof String text) {
            try {
                // Java also reads short forms such as 1-1-1-1-1, so compare with the full one.
                return Optional.of(UUID.fromString(text)).filter(id -> id.toString().equals(text));
            } catch (IllegalArgumentException e) {
                return Optional.empty();
            }
        }
        return Optional.empty();
    }
}
