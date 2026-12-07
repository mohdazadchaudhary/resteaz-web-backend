package com.restaurant.backend.repository;

import com.restaurant.backend.entity.RoadEdge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface RoadEdgeRepository extends JpaRepository<RoadEdge, Long> {

    @Query("""
            select edge from RoadEdge edge
            where edge.fromNode.latitude between :minLatitude and :maxLatitude
              and edge.fromNode.longitude between :minLongitude and :maxLongitude
              and edge.toNode.latitude between :minLatitude and :maxLatitude
              and edge.toNode.longitude between :minLongitude and :maxLongitude
            order by edge.id
            """)
    List<RoadEdge> findWithinBoundingBox(
            @Param("minLatitude") double minLatitude,
            @Param("minLongitude") double minLongitude,
            @Param("maxLatitude") double maxLatitude,
            @Param("maxLongitude") double maxLongitude);
}
