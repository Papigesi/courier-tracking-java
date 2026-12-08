package com.startupheroes_experimental.courier_tracking.security.config;

import com.startupheroes_experimental.courier_tracking.security.handler.SecurityErrorHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    // Actuator and Swagger
    @Bean
    @Order(1)
    public SecurityFilterChain infrastructureSecurityFilterChain(
            HttpSecurity http,
            AuthenticationManager authenticationManager,
            SecurityErrorHandler errorHandler) throws Exception {

        return http
                .securityMatcher(
                        "/actuator/**",
                        "/swagger-ui.html",
                        "/swagger-ui/**",
                        "/v3/api-docs/**"
                )

                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authenticationManager(authenticationManager)

                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(HttpMethod.GET, "/actuator/health")
                        .permitAll()

                        .requestMatchers(HttpMethod.GET, "/actuator/prometheus")
                        .hasRole("MONITORING")

                        .requestMatchers(HttpMethod.GET, "/actuator/**")
                        .hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.GET,
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**"
                        ).hasRole("ADMIN")

                        .anyRequest().denyAll()
                )

                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(
                                errorHandler::handleBasicUnauthorized)
                        .accessDeniedHandler(
                                errorHandler::handleForbidden)
                )

                .httpBasic(basic -> basic
                        .authenticationEntryPoint(
                                errorHandler::handleBasicUnauthorized)
                )

                .build();
    }

    // REST API
    @Bean
    @Order(2)
    public SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtConverter,
            SecurityErrorHandler errorHandler) throws Exception {

        return http
                .csrf(csrf -> csrf.disable())

                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(auth -> auth

                        .requestMatchers(HttpMethod.POST, "/api/auth/login")
                        .permitAll()

                        .requestMatchers(HttpMethod.POST, "/api/couriers")
                        .hasRole("ADMIN")

                        .requestMatchers(HttpMethod.GET, "/api/couriers")
                        .hasRole("ADMIN")

                        .requestMatchers(HttpMethod.POST, "/api/couirers/courier-locations")
                        .hasAnyRole("ADMIN", "COURIER")

                        .requestMatchers(HttpMethod.GET, "/api/stores/**")
                        .hasAnyRole("ADMIN", "COURIER")

                        .anyRequest().denyAll()
                )

                .exceptionHandling(exception -> exception
                        .authenticationEntryPoint(
                                errorHandler::handleBearerUnauthorized)
                        .accessDeniedHandler(
                                errorHandler::handleBearerForbidden)
                )

                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(
                                errorHandler::handleBearerUnauthorized)
                        .accessDeniedHandler(
                                errorHandler::handleBearerForbidden)
                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(jwtConverter)
                        )
                )

                .build();
    }

    @Bean
    public AuthenticationManager authenticationManager(
            UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder) {

        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);

        provider.setPasswordEncoder(passwordEncoder);

        return new ProviderManager(provider);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}