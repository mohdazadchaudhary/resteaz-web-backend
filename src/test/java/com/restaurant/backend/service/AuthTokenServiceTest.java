package com.restaurant.backend.service;

import com.restaurant.backend.dto.AuthDtos.LoginResponse;
import com.restaurant.backend.dto.AuthDtos.UpdateUserRequest;
import com.restaurant.backend.entity.AppUser;
import com.restaurant.backend.entity.AuthToken;
import com.restaurant.backend.entity.UserRole;
import com.restaurant.backend.repository.AppUserRepository;
import com.restaurant.backend.repository.AuthTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthTokenServiceTest {

    private AppUserRepository userRepository;
    private AuthTokenRepository tokenRepository;
    private PasswordEncoder passwordEncoder;
    private AuthTokenService authTokenService;
    private AppUser admin;

    @BeforeEach
    void setUp() {
        userRepository = mock(AppUserRepository.class);
        tokenRepository = mock(AuthTokenRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        authTokenService = new AuthTokenService(
                userRepository, tokenRepository, passwordEncoder, mock(AuditLogService.class), 12);
        admin = new AppUser();
        admin.setId(1L);
        admin.setUsername("admin");
        admin.setPasswordHash("hash");
        admin.setRole(UserRole.ADMIN);
        admin.setActive(true);
    }

    @Test
    void loginReturnsRawTokenButPersistsOnlyItsHash() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        when(tokenRepository.save(any(AuthToken.class))).thenAnswer(invocation -> invocation.getArgument(0));

        LoginResponse response = authTokenService.login("admin", "secret");

        assertEquals("ADMIN", response.user().role());
        ArgumentCaptor<AuthToken> captor = ArgumentCaptor.forClass(AuthToken.class);
        verify(tokenRepository).save(captor.capture());
        assertNotEquals(response.token(), captor.getValue().getTokenHash());
        assertEquals(64, captor.getValue().getTokenHash().length());
        assertTrue(captor.getValue().getExpiresAt().isAfter(LocalDateTime.now()));
    }

    @Test
    void rejectsWrongPassword() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);

        assertThrows(BadCredentialsException.class, () -> authTokenService.login("admin", "wrong"));
        verify(tokenRepository, never()).save(any(AuthToken.class));
    }

    @Test
    void authenticatesValidTokenWithRoleAuthority() {
        when(userRepository.findByUsername("admin")).thenReturn(Optional.of(admin));
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        when(tokenRepository.save(any(AuthToken.class))).thenAnswer(invocation -> invocation.getArgument(0));
        LoginResponse login = authTokenService.login("admin", "secret");
        ArgumentCaptor<AuthToken> captor = ArgumentCaptor.forClass(AuthToken.class);
        verify(tokenRepository).save(captor.capture());
        AuthToken stored = captor.getValue();
        when(tokenRepository.findByTokenHashAndRevokedFalse(stored.getTokenHash()))
                .thenReturn(Optional.of(stored));

        Optional<Authentication> authentication = authTokenService.authenticate(login.token());

        assertTrue(authentication.isPresent());
        assertEquals("ROLE_ADMIN",
                authentication.get().getAuthorities().iterator().next().getAuthority());
    }

    @Test
    void rejectsExpiredToken() {
        AuthToken token = new AuthToken();
        token.setUser(admin);
        token.setTokenHash("hash");
        token.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(tokenRepository.findByTokenHashAndRevokedFalse(anyString()))
                .thenReturn(Optional.of(token));

        assertTrue(authTokenService.authenticate("raw-token").isEmpty());
    }

    @Test
    void logoutRevokesTheToken() {
        AuthToken token = new AuthToken();
        token.setUser(admin);
        token.setTokenHash("hash");
        token.setExpiresAt(LocalDateTime.now().plusHours(1));
        when(tokenRepository.findByTokenHashAndRevokedFalse(anyString()))
                .thenReturn(Optional.of(token));

        authTokenService.logout("raw-token");

        assertTrue(token.isRevoked());
        verify(tokenRepository).save(token);
    }

    @Test
    void refusesToRemoveTheLastActiveAdmin() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.countByRoleAndActiveTrue(UserRole.ADMIN)).thenReturn(1L);

        assertThrows(IllegalStateException.class, () ->
                authTokenService.updateUser(1L, new UpdateUserRequest("KITCHEN", true)));
    }

    @Test
    void deletesUserAndTheirSessions() {
        AppUser kitchen = new AppUser();
        kitchen.setId(2L);
        kitchen.setUsername("kitchen");
        kitchen.setRole(UserRole.KITCHEN);
        kitchen.setActive(true);
        when(userRepository.findById(2L)).thenReturn(Optional.of(kitchen));

        authTokenService.deleteUser(2L, "admin");

        verify(tokenRepository).deleteByUserId(2L);
        verify(userRepository).delete(kitchen);
    }

    @Test
    void refusesToDeleteYourOwnAccount() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(IllegalStateException.class, () -> authTokenService.deleteUser(1L, "admin"));
        verify(userRepository, never()).delete(any(AppUser.class));
    }

    @Test
    void refusesToDeleteTheLastActiveAdmin() {
        AppUser otherAdmin = new AppUser();
        otherAdmin.setId(3L);
        otherAdmin.setUsername("boss");
        otherAdmin.setRole(UserRole.ADMIN);
        otherAdmin.setActive(true);
        when(userRepository.findById(3L)).thenReturn(Optional.of(otherAdmin));
        when(userRepository.countByRoleAndActiveTrue(UserRole.ADMIN)).thenReturn(1L);

        assertThrows(IllegalStateException.class, () -> authTokenService.deleteUser(3L, "admin"));
        verify(userRepository, never()).delete(any(AppUser.class));
    }
}
