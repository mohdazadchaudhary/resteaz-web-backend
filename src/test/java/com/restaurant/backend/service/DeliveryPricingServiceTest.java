package com.restaurant.backend.service;

import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.service.routing.RestaurantPickupPointResolver;
import com.restaurant.backend.service.routing.RoutePoint;
import com.restaurant.backend.service.routing.RouteResult;
import com.restaurant.backend.service.routing.RoutingProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DeliveryPricingServiceTest {

    private RoutingProvider routingProvider;
    private DeliveryPricingService pricingService;
    private Restaurant restaurant;

    @BeforeEach
    void setUp() {
        routingProvider = mock(RoutingProvider.class);
        pricingService = new DeliveryPricingService(
                routingProvider,
                new RestaurantPickupPointResolver(12.9716, 77.5946),
                new BigDecimal("20"),
                new BigDecimal("2"),
                new BigDecimal("8"),
                new BigDecimal("20"),
                new BigDecimal("500"));
        restaurant = new Restaurant();
        restaurant.setId(7L);
        restaurant.setName("Test Restaurant");
        restaurant.setActive(true);
    }

    @Test
    void chargesOnlyTheBaseFeeWithinIncludedDistance() {
        when(routingProvider.route(any(RoutePoint.class), any(RoutePoint.class),
                eq(RoutePreference.FASTEST_TIME))).thenReturn(route(1_200, 180));

        DeliveryPricingService.PricingQuote quote = pricingService.quote(
                restaurant, new RoutePoint(12.98, 77.60), new BigDecimal("150"));

        assertEquals(20.00, quote.finalFee().doubleValue(), 0.001);
        assertEquals(0.00, quote.additionalDistanceFee().doubleValue(), 0.001);
        assertEquals(1.2, quote.distanceKilometers(), 0.001);
        assertEquals(0.0, quote.billableKilometers(), 0.001);
    }

    @Test
    void chargesPerAdditionalKilometerBeyondTheIncludedDistance() {
        when(routingProvider.route(any(RoutePoint.class), any(RoutePoint.class),
                eq(RoutePreference.FASTEST_TIME))).thenReturn(route(5_000, 600));

        DeliveryPricingService.PricingQuote quote = pricingService.quote(
                restaurant, new RoutePoint(12.98, 77.60), new BigDecimal("150"));

        assertEquals(24.00, quote.additionalDistanceFee().doubleValue(), 0.001);
        assertEquals(44.00, quote.finalFee().doubleValue(), 0.001);
        assertEquals(3.0, quote.billableKilometers(), 0.001);
    }

    @Test
    void appliesTheMinimumChargeWhenRulesProduceLess() {
        DeliveryPricingService minimumService = new DeliveryPricingService(
                routingProvider,
                new RestaurantPickupPointResolver(12.9716, 77.5946),
                new BigDecimal("10"),
                new BigDecimal("2"),
                new BigDecimal("1"),
                new BigDecimal("25"),
                BigDecimal.ZERO);
        when(routingProvider.route(any(RoutePoint.class), any(RoutePoint.class),
                eq(RoutePreference.FASTEST_TIME))).thenReturn(route(3_000, 300));

        DeliveryPricingService.PricingQuote quote = minimumService.quote(
                restaurant, new RoutePoint(12.98, 77.60), null);

        assertEquals(25.00, quote.finalFee().doubleValue(), 0.001);
    }

    @Test
    void waivesTheFeeAboveTheFreeDeliverySubtotal() {
        when(routingProvider.route(any(RoutePoint.class), any(RoutePoint.class),
                eq(RoutePreference.FASTEST_TIME))).thenReturn(route(5_000, 600));

        DeliveryPricingService.PricingQuote quote = pricingService.quote(
                restaurant, new RoutePoint(12.98, 77.60), new BigDecimal("750"));

        assertEquals(44.00, quote.discount().doubleValue(), 0.001);
        assertEquals(0.00, quote.finalFee().doubleValue(), 0.001);
    }

    @Test
    void usesThePickupPointAsRouteOrigin() {
        restaurant.setLatitude(19.0760);
        restaurant.setLongitude(72.8777);
        when(routingProvider.route(any(RoutePoint.class), any(RoutePoint.class),
                eq(RoutePreference.FASTEST_TIME))).thenReturn(route(2_500, 240));

        pricingService.quote(restaurant, new RoutePoint(19.1197, 72.9051), null);

        verify(routingProvider).route(
                new RoutePoint(19.0760, 72.8777),
                new RoutePoint(19.1197, 72.9051),
                RoutePreference.FASTEST_TIME);
    }

    private RouteResult route(double distanceMeters, double durationSeconds) {
        RoutePoint origin = new RoutePoint(12.9716, 77.5946);
        RoutePoint destination = new RoutePoint(12.98, 77.60);
        return new RouteResult(origin, destination, origin, destination,
                RoutePreference.FASTEST_TIME, "TEST_PROVIDER",
                List.of(), List.of(origin, destination), distanceMeters, durationSeconds);
    }
}
