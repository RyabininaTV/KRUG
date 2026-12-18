package com.krug.friendservice.security;

import com.krug.friendservice.config.ApplicationConfig;
import com.krug.friendservice.exception.BusinessLogicException;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.source.JWKSourceBuilder;
import com.nimbusds.jose.proc.BadJOSEException;
import com.nimbusds.jose.proc.JWSVerificationKeySelector;
import com.nimbusds.jose.proc.SecurityContext;
import com.nimbusds.jwt.proc.DefaultJWTClaimsVerifier;
import com.nimbusds.jwt.proc.DefaultJWTProcessor;
import com.nimbusds.jwt.JWTClaimsSet;
import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerRequestFilter;
import lombok.NonNull;

import java.net.URI;
import java.text.ParseException;
import java.util.Arrays;
import java.util.Set;

import static com.krug.friendservice.exception.BusinessErrorType.USER_NOT_IDENTIFIED;

@Authenticated
public final class JwtAuthentication implements ContainerRequestFilter {

    private final DefaultJWTProcessor<SecurityContext> verifier;

    private JwtAuthentication(DefaultJWTProcessor<SecurityContext> verifier) {
        this.verifier = verifier;
    }

    public static @NonNull JwtAuthentication create(@NonNull ApplicationConfig config) throws Exception {
        boolean enabled = Arrays.stream(config.value("MICRONAUT_ENVIRONMENTS", "").split(","))
                .map(String::strip).anyMatch("jwt"::equals);
        if (!Boolean.parseBoolean(config.value("JWT_ENABLED", Boolean.toString(enabled)))) {
            return new JwtAuthentication(null);
        }
        String issuer = config.require("JWT_ISSUER", "jwt.issuer");
        String audience = config.require("JWT_AUDIENCE", "jwt.audience");
        DefaultJWTProcessor<SecurityContext> processor = new DefaultJWTProcessor<>();
        processor.setJWSKeySelector(new JWSVerificationKeySelector<>(JWSAlgorithm.RS256,
                JWKSourceBuilder.<SecurityContext>create(
                        URI.create(config.require("JWT_JWKS_URL", "jwt.jwks-url")).toURL()
                ).build()));
        processor.setJWTClaimsSetVerifier(new DefaultJWTClaimsVerifier<>(Set.of(audience),
                new JWTClaimsSet.Builder().issuer(issuer).build(), Set.of("exp", "sub"), Set.of()));
        return new JwtAuthentication(processor);
    }

    @Override
    public void filter(@NonNull ContainerRequestContext ctx) {
        String authorization = ctx.getHeaderString("Authorization");
        if (verifier == null || authorization == null || !authorization.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
        }
        try {
            String subject = verifier.process(authorization.substring(7), null).getSubject();
            long id = Long.parseLong(subject);
            if (id <= 0 || !Long.toString(id).equals(subject)) {
                throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
            }
            boolean secure = ctx.getSecurityContext().isSecure();
            ctx.setSecurityContext(new jakarta.ws.rs.core.SecurityContext() {
                @Override
                public java.security.Principal getUserPrincipal() {
                    return () -> subject;
                }

                @Override
                public boolean isUserInRole(String role) {
                    return false;
                }

                @Override
                public boolean isSecure() {
                    return secure;
                }

                @Override
                public String getAuthenticationScheme() {
                    return "Bearer";
                }
            });
        } catch (ParseException | BadJOSEException | JOSEException | NumberFormatException exception) {
            throw BusinessLogicException.of(USER_NOT_IDENTIFIED);
        }
    }
}
