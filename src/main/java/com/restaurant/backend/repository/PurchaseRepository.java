package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Purchase;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    @EntityGraph(attributePaths = {"supplier", "items", "items.groceryItem"})
    List<Purchase> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"supplier", "items", "items.groceryItem"})
    Optional<Purchase> findWithItemsById(Long id);

    List<Purchase> findByPurchaseDateBetween(LocalDate from, LocalDate to);
}
