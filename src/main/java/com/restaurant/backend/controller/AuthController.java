package com.restaurant.backend.controller;

import com.restaurant.backend.dto.AuthDtos.LoginRequest;
import com.restaurant.backend.dto.AuthDtos.LoginResponse;
import com.restaurant.backend.dto.AuthDtos.UserResponse;
import com.restaurant.backend.service.AuthTokenService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@CrossOrigin(origins = "*")
public class AuthController {

    private static final String BEARER_PREFIX = "Bearer ";

    private final AuthTokenService authTokenService;

    public AuthController(AuthTokenService authTokenService) {
        this.authTokenService = authTokenService;
    }

    @PostMapping("/login")
    public LoginResponse login(@RequestBody(required = false) LoginRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Login request is required");
        }
        return authTokenService.login(request.username(), request.password());
    }

    @GetMapping("/me")
    public UserResponse me(Authentication authentication) {
        return authTokenService.currentUser(authentication);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        if (authorization != null && authorization.startsWith(BEARER_PREFIX)) {
            authTokenService.logout(authorization.substring(BEARER_PREFIX.length()));
        }
        return ResponseEntity.noContent().build();
    }
}
