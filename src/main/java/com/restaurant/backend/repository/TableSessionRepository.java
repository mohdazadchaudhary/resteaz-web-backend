package com.restaurant.backend.repository;

import com.restaurant.backend.entity.TableSession;
import com.restaurant.backend.entity.TableSessionStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TableSessionRepository extends JpaRepository<TableSession, Long> {

    @EntityGraph(attributePaths = {"table", "table.restaurant"})
    Optional<TableSession> findFirstByTableIdAndStatusInOrderByOpenedAtDesc(
            Long tableId, Collection<TableSessionStatus> statuses);

    @EntityGraph(attributePaths = {"table", "table.restaurant"})
    List<TableSession> findByStatusInOrderByOpenedAtDesc(Collection<TableSessionStatus> statuses);

    @EntityGraph(attributePaths = {"table", "table.restaurant"})
    List<TableSession> findAllByOrderByOpenedAtDesc();

    @EntityGraph(attributePaths = {"table", "table.restaurant"})
    Optional<TableSession> findWithTableById(Long id);
}
