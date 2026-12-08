package com.startupheroes_experimental.courier_tracking.security.controller;

import com.startupheroes_experimental.courier_tracking.security.dto.LoginRequest;
import com.startupheroes_experimental.courier_tracking.security.dto.LoginResponse;
import com.startupheroes_experimental.courier_tracking.security.jwt.JwtService;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.*;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;


@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentication", description = "Access token management")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthController(AuthenticationManager authenticationManager, JwtService jwtService) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {

        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.username(),
                        request.password()
                )
        );

        boolean monitoringAccount = authentication.getAuthorities()
                .stream()
                .anyMatch(authority ->
                        authority.getAuthority().equals("ROLE_MONITORING"));

        if (monitoringAccount) {
            throw new AccessDeniedException("Access denied");
        }

        String token = jwtService.generateToken(authentication);

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .body(new LoginResponse(
                        token,
                        "Bearer",
                        jwtService.getExpiration()
                ));
    }
}