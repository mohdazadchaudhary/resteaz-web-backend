package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Order;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.List;

public interface OrderRepository extends JpaRepository<Order, Long> {

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.menuItem WHERE o.id = :id")
    Optional<Order> findByIdWithItems(@Param("id") Long id);

    Optional<Order> findByIdempotencyKey(String idempotencyKey);

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.menuItem mi "
            + "LEFT JOIN FETCH mi.category "
            + "WHERE o.createdAt BETWEEN :from AND :to ORDER BY o.createdAt")
    List<Order> findByCreatedAtBetweenWithItems(
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.menuItem "
            + "WHERE o.restaurant.id = :restaurantId AND "
            + "(o.paymentMethod = com.restaurant.backend.entity.PaymentMethod.COUNTER "
            + "OR o.paymentStatus = com.restaurant.backend.entity.PaymentStatus.SUCCESS) "
            + "ORDER BY o.createdAt DESC")
    List<Order> findByRestaurantIdWithItems(@Param("restaurantId") Long restaurantId);

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.menuItem "
            + "WHERE o.table.id = :tableId ORDER BY o.createdAt DESC")
    List<Order> findByTableIdWithItems(@Param("tableId") Long tableId);

    @Query("SELECT DISTINCT o FROM Order o LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.menuItem "
            + "WHERE o.tableSession.id = :sessionId ORDER BY o.createdAt")
    List<Order> findByTableSessionIdWithItems(@Param("sessionId") Long sessionId);
}
