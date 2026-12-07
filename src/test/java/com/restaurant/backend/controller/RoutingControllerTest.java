package com.restaurant.backend.controller;

import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.repository.RoadEdgeRepository;
import com.restaurant.backend.repository.RoadNodeRepository;
import com.restaurant.backend.service.routing.RouteNotFoundException;
import com.restaurant.backend.service.routing.RoutePoint;
import com.restaurant.backend.service.routing.RouteResult;
import com.restaurant.backend.service.routing.RoutingProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RoutingControllerTest {

    private RoutingProvider routingProvider;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        routingProvider = mock(RoutingProvider.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new RoutingController(
                routingProvider, mock(RoadNodeRepository.class), mock(RoadEdgeRepository.class))).build();
    }

    @Test
    void plansRouteThroughProvider() throws Exception {
        RoutePoint origin = new RoutePoint(12.9000, 77.5000);
        RoutePoint destination = new RoutePoint(12.9100, 77.5100);
        when(routingProvider.route(eq(origin), eq(destination), eq(RoutePreference.SHORTEST_DISTANCE)))
                .thenReturn(new RouteResult(
                        origin, destination, origin, destination,
                        RoutePreference.SHORTEST_DISTANCE, "TEST_PROVIDER",
                        List.of(), List.of(origin, destination), 1200, 90));

        mockMvc.perform(post("/api/routing/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"originLatitude":12.9,"originLongitude":77.5,
                                 "destinationLatitude":12.91,"destinationLongitude":77.51}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.distanceMeters").value(1200.0))
                .andExpect(jsonPath("$.durationSeconds").value(90.0))
                .andExpect(jsonPath("$.preference").value("SHORTEST_DISTANCE"));
    }

    @Test
    void rejectsMissingCoordinates() throws Exception {
        mockMvc.perform(post("/api/routing/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"originLatitude":12.9}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void returnsUnprocessableWhenNoRouteExists() throws Exception {
        when(routingProvider.route(any(RoutePoint.class), any(RoutePoint.class),
                any(RoutePreference.class))).thenThrow(new RouteNotFoundException("No route exists"));

        mockMvc.perform(post("/api/routing/route")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"originLatitude":12.9,"originLongitude":77.5,
                                 "destinationLatitude":12.91,"destinationLongitude":77.51}
                                """))
                .andExpect(status().isUnprocessableEntity());
    }
}
