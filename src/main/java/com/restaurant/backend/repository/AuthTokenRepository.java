package com.restaurant.backend.repository;

import com.restaurant.backend.entity.AuthToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AuthTokenRepository extends JpaRepository<AuthToken, Long> {

    Optional<AuthToken> findByTokenHashAndRevokedFalse(String tokenHash);

    long deleteByExpiresAtBefore(LocalDateTime cutoff);

    void deleteByUserId(Long userId);
}
