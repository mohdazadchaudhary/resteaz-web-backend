package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Payment;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    @EntityGraph(attributePaths = "order")
    List<Payment> findAllByOrderByCreatedAtDesc();
}
