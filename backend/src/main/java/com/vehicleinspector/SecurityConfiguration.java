package com.vehicleinspector;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.OAuth2ProtectedResourceMetadataFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.DefaultCsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Every request needs a login token from Keycloak, except the health check. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
@EnableMethodSecurity
class SecurityConfiguration {

    private static final Set<String> STAFF_ROLES =
            Set.of("tenant_admin", "inspector", "reviewer", "auditor");

    @Bean
    SecurityFilterChain security(
            HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver problems) {
        JwtAuthenticationConverter login = new JwtAuthenticationConverter();
        login.setJwtGrantedAuthoritiesConverter(SecurityConfiguration::staffRoles);

        AuthenticationEntryPoint notLoggedIn =
                (request, response, e) -> problems.resolveException(request, response, null, e);
        AccessDeniedHandler notAllowed =
                (request, response, e) -> problems.resolveException(request, response, null, e);

        http.authorizeHttpRequests(requests -> {
            requests.requestMatchers(
                            "/actuator/health",
                            "/actuator/health/liveness",
                            "/actuator/health/readiness")
                    .permitAll();
            // The answer to a request that already failed.
            requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll();
            requests.anyRequest().authenticated();
        });
        http.oauth2ResourceServer(server ->
                server.jwt(jwt -> jwt.jwtAuthenticationConverter(login))
                        .authenticationEntryPoint(notLoggedIn));
        http.exceptionHandling(errors ->
                errors.authenticationEntryPoint(notLoggedIn).accessDeniedHandler(notAllowed));
        http.addFilterBefore(new ProblemFilter(problems), SecurityContextHolderFilter.class);
        http.sessionManagement(
                sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        // Spring skips this check for requests with a login token, which another site cannot send.
        http.csrf(csrf -> csrf.csrfTokenRepository(new NoCsrfTokens()));
        http.logout(AbstractHttpConfigurer::disable);

        SecurityFilterChain chain = http.build();
        // Spring adds this page, open to everyone, and has no setting to leave it out.
        chain.getFilters().removeIf(OAuth2ProtectedResourceMetadataFilter.class::isInstance);
        return chain;
    }

    /** Spring accepts tokens that never expire unless it is told not to. */
    @Bean
    OAuth2TokenValidator<Jwt> expiry() {
        JwtTimestampValidator validator = new JwtTimestampValidator();
        validator.setAllowEmptyExpiryClaim(false);
        return validator;
    }

    private static Collection<GrantedAuthority> staffRoles(Jwt token) {
        if (token.getClaims().get("realm_access") instanceof Map<?, ?> access
                && access.get("roles") instanceof List<?> roles) {
            return roles.stream()
                    .filter(STAFF_ROLES::contains)
                    .<GrantedAuthority>map(role -> new SimpleGrantedAuthority("ROLE_" + role))
                    .toList();
        }
        return List.of();
    }

    /**
     * Remembers no token, so no session or cookie is needed and only a login token gets through.
     */
    private static final class NoCsrfTokens implements CsrfTokenRepository {

        @Override
        public CsrfToken generateToken(HttpServletRequest request) {
            return new DefaultCsrfToken("X-CSRF-TOKEN", "_csrf", UUID.randomUUID().toString());
        }

        @Override
        public void saveToken(
                CsrfToken token, HttpServletRequest request, HttpServletResponse response) {
            // Nothing to remember.
        }

        @Override
        public CsrfToken loadToken(HttpServletRequest request) {
            return null;
        }
    }

    /** Gives errors in the login check itself, which runs before any controller, our format. */
    private static final class ProblemFilter extends OncePerRequestFilter {

        private final HandlerExceptionResolver problems;

        ProblemFilter(HandlerExceptionResolver problems) {
            this.problems = problems;
        }

        @Override
        protected void doFilterInternal(
                HttpServletRequest request, HttpServletResponse response, FilterChain next)
                throws ServletException, IOException {
            try {
                next.doFilter(request, response);
            } catch (RuntimeException e) {
                if (response.isCommitted()
                        || problems.resolveException(request, response, null, e) == null) {
                    throw e;
                }
            }
        }
    }
}
