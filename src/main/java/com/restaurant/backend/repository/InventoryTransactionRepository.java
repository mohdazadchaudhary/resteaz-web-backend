package com.restaurant.backend.repository;

import com.restaurant.backend.entity.InventoryTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, Long> {

    List<InventoryTransaction> findTop100ByOrderByCreatedAtDesc();

    List<InventoryTransaction> findByItemIdOrderByCreatedAtDesc(Long itemId);

    long countByCreatedAtBetween(LocalDateTime from, LocalDateTime to);
}
