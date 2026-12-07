package com.restaurant.backend.repository;

import com.restaurant.backend.entity.RoadNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RoadNodeRepository extends JpaRepository<RoadNode, Long> {

    @Query("""
            select node from RoadNode node
            where node.latitude between :minLatitude and :maxLatitude
              and node.longitude between :minLongitude and :maxLongitude
            order by node.id
            """)
    List<RoadNode> findWithinBoundingBox(
            @Param("minLatitude") double minLatitude,
            @Param("minLongitude") double minLongitude,
            @Param("maxLatitude") double maxLatitude,
            @Param("maxLongitude") double maxLongitude);
}
