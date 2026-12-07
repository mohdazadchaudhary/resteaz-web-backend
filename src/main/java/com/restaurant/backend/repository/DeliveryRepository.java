package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Delivery;
import com.restaurant.backend.entity.DeliveryStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {

    Optional<Delivery> findByOrderId(Long orderId);

    List<Delivery> findByRestaurantIdOrderByCreatedAtDesc(Long restaurantId);

    List<Delivery> findByStatusInOrderByCreatedAtDesc(Collection<DeliveryStatus> statuses);

    long countByStatusIn(Collection<DeliveryStatus> statuses);
}
