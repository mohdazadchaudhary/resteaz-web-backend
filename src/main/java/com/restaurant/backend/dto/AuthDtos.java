package com.restaurant.backend.dto;

import java.time.LocalDateTime;

/**
 * Authentication and staff-user payloads. Password hashes never leave the
 * backend.
 */
public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(String username, String password) {
    }

    public record UserResponse(Long id, String username, String role, boolean active) {
    }

    public record LoginResponse(String token, LocalDateTime expiresAt, UserResponse user) {
    }

    public record CreateUserRequest(String username, String password, String role) {
    }

    public record UpdateUserRequest(String role, Boolean active) {
    }
}
