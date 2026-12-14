package com.restaurant.backend.service;

import com.restaurant.backend.dto.AuthDtos.CreateUserRequest;
import com.restaurant.backend.dto.AuthDtos.LoginResponse;
import com.restaurant.backend.dto.AuthDtos.UpdateUserRequest;
import com.restaurant.backend.dto.AuthDtos.UserResponse;
import com.restaurant.backend.entity.AppUser;
import com.restaurant.backend.entity.AuthToken;
import com.restaurant.backend.entity.UserRole;
import com.restaurant.backend.repository.AppUserRepository;
import com.restaurant.backend.repository.AuthTokenRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Issues and validates opaque bearer tokens. Raw tokens are returned once to
 * the client; only their SHA-256 hash is persisted.
 */
@Service
public class AuthTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MIN_PASSWORD_LENGTH = 8;

    private final AppUserRepository userRepository;
    private final AuthTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;
    private final long tokenTtlHours;

    public AuthTokenService(AppUserRepository userRepository,
                            AuthTokenRepository tokenRepository,
                            PasswordEncoder passwordEncoder,
                            AuditLogService auditLogService,
                            @Value("${app.security.token-ttl-hours:12}") long tokenTtlHours) {
        if (tokenTtlHours <= 0) {
            throw new IllegalArgumentException("Token TTL must be positive");
        }
        this.userRepository = userRepository;
        this.tokenRepository = tokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
        this.tokenTtlHours = tokenTtlHours;
    }

    @Transactional
    public LoginResponse login(String username, String password) {
        String normalized = username == null ? "" : username.trim();
        if (normalized.isEmpty() || password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Username and password are required");
        }
        AppUser user = userRepository.findByUsername(normalized)
                .filter(AppUser::isActive)
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid username or password");
        }
        tokenRepository.deleteByExpiresAtBefore(LocalDateTime.now());
        String rawToken = generateToken();
        AuthToken token = new AuthToken();
        token.setUser(user);
        token.setTokenHash(hash(rawToken));
        token.setExpiresAt(LocalDateTime.now().plusHours(tokenTtlHours));
        tokenRepository.save(token);
        return new LoginResponse(rawToken, token.getExpiresAt(), mapUser(user));
    }

    /**
     * Resolves a raw bearer token to a Spring authentication, when the token
     * exists, is not revoked or expired, and its user is still active.
     */
    @Transactional(readOnly = true)
    public Optional<Authentication> authenticate(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        return tokenRepository.findByTokenHashAndRevokedFalse(hash(rawToken))
                .filter(token -> token.getExpiresAt().isAfter(LocalDateTime.now()))
                .filter(token -> token.getUser().isActive())
                .map(token -> new UsernamePasswordAuthenticationToken(
                        token.getUser().getUsername(),
                        null,
                        List.of(new SimpleGrantedAuthority(
                                "ROLE_" + token.getUser().getRole().name()))));
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        tokenRepository.findByTokenHashAndRevokedFalse(hash(rawToken)).ifPresent(token -> {
            token.setRevoked(true);
            tokenRepository.save(token);
        });
    }

    @Transactional(readOnly = true)
    public UserResponse currentUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BadCredentialsException("Authentication is required");
        }
        return userRepository.findByUsername(authentication.getName())
                .map(this::mapUser)
                .orElseThrow(() -> new BadCredentialsException("User no longer exists"));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> getUsers() {
        return userRepository.findAll().stream().map(this::mapUser).toList();
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("User request is required");
        }
        String username = request.username() == null ? "" : request.username().trim().toLowerCase(Locale.ROOT);
        if (username.length() < 3 || username.length() > 60) {
            throw new IllegalArgumentException("Username must be 3 to 60 characters");
        }
        if (request.password() == null || request.password().length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException("Password must be at least " + MIN_PASSWORD_LENGTH + " characters");
        }
        if (userRepository.existsByUsername(username)) {
            throw new IllegalStateException("Username already exists: " + username);
        }
        AppUser user = new AppUser();
        user.setUsername(username);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole(parseRole(request.role()));
        AppUser saved = userRepository.save(user);
        auditLogService.record("CREATE", "USER", saved.getId(), saved.getUsername() + " " + saved.getRole());
        return mapUser(saved);
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        if (id == null || request == null) {
            throw new IllegalArgumentException("User ID and request are required");
        }
        AppUser user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        UserRole nextRole = request.role() == null ? user.getRole() : parseRole(request.role());
        boolean nextActive = request.active() == null ? user.isActive() : request.active();
        boolean removesAdmin = user.getRole() == UserRole.ADMIN && user.isActive()
                && (nextRole != UserRole.ADMIN || !nextActive);
        if (removesAdmin && userRepository.countByRoleAndActiveTrue(UserRole.ADMIN) <= 1) {
            throw new IllegalStateException("At least one active admin account is required");
        }
        user.setRole(nextRole);
        user.setActive(nextActive);
        AppUser saved = userRepository.save(user);
        auditLogService.record("UPDATE", "USER", saved.getId(),
                saved.getUsername() + " " + saved.getRole() + " active=" + saved.isActive());
        return mapUser(saved);
    }

    @Transactional
    public void deleteUser(Long id, String actorUsername) {
        if (id == null) {
            throw new IllegalArgumentException("User ID is required");
        }
        AppUser user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        if (actorUsername != null && actorUsername.equalsIgnoreCase(user.getUsername())) {
            throw new IllegalStateException("You cannot delete your own account");
        }
        if (user.getRole() == UserRole.ADMIN && user.isActive()
                && userRepository.countByRoleAndActiveTrue(UserRole.ADMIN) <= 1) {
            throw new IllegalStateException("At least one active admin account is required");
        }
        tokenRepository.deleteByUserId(id);
        userRepository.delete(user);
        auditLogService.record("DELETE", "USER", id, user.getUsername());
    }

    private UserRole parseRole(String value) {
        if (value == null || value.isBlank()) {
            return UserRole.MANAGER;
        }
        try {
            return UserRole.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported role: " + value);
        }
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available", exception);
        }
    }

    private UserResponse mapUser(AppUser user) {
        return new UserResponse(user.getId(), user.getUsername(),
                user.getRole().name(), user.isActive());
    }
}
