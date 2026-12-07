package com.restaurant.backend.repository;

import com.restaurant.backend.entity.GroceryItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface GroceryItemRepository extends JpaRepository<GroceryItem, Long> {

    List<GroceryItem> findByActiveTrueOrderByNameAsc();

    long countByActiveTrue();
}
