package com.smartroute.product.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartroute.product.security.ErrorResponseWriter;
import com.smartroute.product.security.InternalApiKeyFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Security rules of the product-service.
 * - Stateless: no HTTP session, every request carries its own JWT (Bearer token).
 * - CSRF is off because there are no cookies/sessions (the gateway owns CORS).
 * - GET on products and categories is public; any other method on them needs ROLE_ADMIN.
 * - /internal/** is open for Spring Security but guarded by InternalApiKeyFilter (shared secret).
 * - 401 and 403 are written as the common JSON error body.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   ObjectMapper objectMapper,
                                                   @Value("${app.internal.api-key}") String internalApiKey)
            throws Exception {
        ErrorResponseWriter errorWriter = new ErrorResponseWriter(objectMapper);

        AuthenticationEntryPoint entryPoint = (request, response, exception) ->
                errorWriter.write(request, response, HttpStatus.UNAUTHORIZED, unauthorizedMessage(exception));
        AccessDeniedHandler deniedHandler = (request, response, exception) ->
                errorWriter.write(request, response, HttpStatus.FORBIDDEN, "Access denied");

        http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health", "/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        .requestMatchers("/internal/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/products", "/api/products/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categories", "/api/categories/**").permitAll()
                        .requestMatchers("/api/products", "/api/products/**").hasRole("ADMIN")
                        .requestMatchers("/api/categories", "/api/categories/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .addFilterBefore(new InternalApiKeyFilter(internalApiKey, errorWriter),
                        UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /** Maps the token claim "roles": ["ADMIN"] to the authority ROLE_ADMIN so hasRole("ADMIN") works. */
    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    /** Distinguishes an expired token, an otherwise invalid token and a missing token. */
    private static String unauthorizedMessage(AuthenticationException exception) {
        if (exception instanceof OAuth2AuthenticationException) {
            Throwable t = exception;
            while (t != null) {
                String message = t.getMessage();
                if (message != null && message.toLowerCase().contains("expired")) {
                    return "Token expired";
                }
                t = t.getCause() == t ? null : t.getCause();
            }
            return "Invalid token";
        }
        return "Authentication required";
    }
}
