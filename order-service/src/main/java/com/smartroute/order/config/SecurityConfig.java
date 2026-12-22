package com.smartroute.order.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartroute.order.security.InternalApiKeyFilter;
import com.smartroute.order.security.JsonErrorWriter;
import com.smartroute.order.security.RestAccessDeniedHandler;
import com.smartroute.order.security.RestAuthenticationEntryPoint;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Security rules of the order service: stateless JWT resource server.
 * - Stateless: no HTTP session; every request carries its own bearer token.
 * - CSRF is disabled because there are no cookies or browser sessions to forge.
 * - /internal/** is open at chain level but guarded by InternalApiKeyFilter (service-to-service key).
 * - ADMIN-only endpoints are enforced here with matchers; owner checks happen in OrderService.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, ObjectMapper objectMapper,
                                                   @Value("${app.internal.api-key}") String internalApiKey)
            throws Exception {
        JsonErrorWriter errorWriter = new JsonErrorWriter(objectMapper);
        RestAuthenticationEntryPoint entryPoint = new RestAuthenticationEntryPoint(errorWriter);
        RestAccessDeniedHandler accessDeniedHandler = new RestAccessDeniedHandler(errorWriter);
        InternalApiKeyFilter internalApiKeyFilter = new InternalApiKeyFilter(internalApiKey, errorWriter);

        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/actuator/health/**", "/actuator/info").permitAll()
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        .requestMatchers("/internal/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/orders").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/orders/*/status").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(handling -> handling
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter())))
                .addFilterBefore(internalApiKeyFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /** Maps the "roles" claim (["ADMIN","USER"]) to authorities ROLE_ADMIN, ROLE_USER. */
    private JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
