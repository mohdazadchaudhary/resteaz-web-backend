package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Offer;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface OfferRepository extends JpaRepository<Offer, Long> {

    Optional<Offer> findByCode(String code);

    boolean existsByCode(String code);
}
