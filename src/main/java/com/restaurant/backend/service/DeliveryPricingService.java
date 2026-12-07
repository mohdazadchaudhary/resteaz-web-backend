package com.restaurant.backend.service;

import com.restaurant.backend.entity.Restaurant;
import com.restaurant.backend.entity.RoutePreference;
import com.restaurant.backend.service.routing.RestaurantPickupPointResolver;
import com.restaurant.backend.service.routing.RoutePoint;
import com.restaurant.backend.service.routing.RouteResult;
import com.restaurant.backend.service.routing.RoutingProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Computes the delivery fee from the actual road-route distance returned by the
 * routing engine (never straight-line distance). All rules are configurable:
 * base fee, included distance, per-kilometer fee, minimum charge and an
 * optional free-delivery threshold based on the food subtotal.
 */
@Service
public class DeliveryPricingService {

    private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);

    private final RoutingProvider routingProvider;
    private final RestaurantPickupPointResolver pickupPointResolver;
    private final BigDecimal baseFee;
    private final BigDecimal includedKilometers;
    private final BigDecimal perKilometerFee;
    private final BigDecimal minimumFee;
    private final BigDecimal freeDeliverySubtotal;

    public DeliveryPricingService(
            RoutingProvider routingProvider,
            RestaurantPickupPointResolver pickupPointResolver,
            @Value("${app.delivery.pricing.base-fee:20}") BigDecimal baseFee,
            @Value("${app.delivery.pricing.included-kilometers:2}") BigDecimal includedKilometers,
            @Value("${app.delivery.pricing.per-kilometer-fee:8}") BigDecimal perKilometerFee,
            @Value("${app.delivery.pricing.minimum-fee:20}") BigDecimal minimumFee,
            @Value("${app.delivery.pricing.free-delivery-subtotal:0}") BigDecimal freeDeliverySubtotal) {
        requireNonNegative(baseFee, "base fee");
        requireNonNegative(includedKilometers, "included kilometers");
        requireNonNegative(perKilometerFee, "per kilometer fee");
        requireNonNegative(minimumFee, "minimum fee");
        requireNonNegative(freeDeliverySubtotal, "free delivery subtotal");
        this.routingProvider = routingProvider;
        this.pickupPointResolver = pickupPointResolver;
        this.baseFee = baseFee;
        this.includedKilometers = includedKilometers;
        this.perKilometerFee = perKilometerFee;
        this.minimumFee = minimumFee;
        this.freeDeliverySubtotal = freeDeliverySubtotal;
    }

    public PricingQuote quote(Restaurant restaurant, RoutePoint destination, BigDecimal orderSubtotal) {
        if (restaurant == null) {
            throw new IllegalArgumentException("Restaurant is required for a delivery quote");
        }
        RoutePoint origin = pickupPointResolver.resolve(restaurant);
        RouteResult route = routingProvider.route(origin, destination, RoutePreference.FASTEST_TIME);
        return calculate(restaurant.getId(), route, orderSubtotal);
    }

    public PricingQuote calculate(Long restaurantId, RouteResult route, BigDecimal orderSubtotal) {
        if (route == null) {
            throw new IllegalArgumentException("Route is required for a delivery quote");
        }
        BigDecimal distanceKilometers = BigDecimal.valueOf(route.distanceMeters())
                .divide(THOUSAND, 3, RoundingMode.HALF_UP);
        BigDecimal billableKilometers = distanceKilometers.subtract(includedKilometers)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal additionalDistanceFee = perKilometerFee.multiply(billableKilometers)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal chargeBeforeDiscount = baseFee.add(additionalDistanceFee)
                .max(minimumFee)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal discount = BigDecimal.ZERO;
        if (freeDeliverySubtotal.signum() > 0 && orderSubtotal != null
                && orderSubtotal.compareTo(freeDeliverySubtotal) >= 0) {
            discount = chargeBeforeDiscount;
        }
        BigDecimal finalFee = chargeBeforeDiscount.subtract(discount).setScale(2, RoundingMode.HALF_UP);

        return new PricingQuote(
                restaurantId,
                route.distanceMeters(),
                distanceKilometers.doubleValue(),
                route.durationSeconds(),
                route.durationSeconds() / 60.0,
                baseFee.setScale(2, RoundingMode.HALF_UP),
                includedKilometers,
                billableKilometers.doubleValue(),
                additionalDistanceFee,
                discount.setScale(2, RoundingMode.HALF_UP),
                finalFee,
                "INR",
                route.provider());
    }

    private static void requireNonNegative(BigDecimal value, String label) {
        if (value == null || value.signum() < 0) {
            throw new IllegalArgumentException("Delivery pricing " + label + " must be zero or positive");
        }
    }

    /**
     * Full fee breakdown for the checkout UI. Money values use INR with two
     * decimal places.
     */
    public record PricingQuote(
            Long restaurantId,
            double distanceMeters,
            double distanceKilometers,
            double durationSeconds,
            double estimatedMinutes,
            BigDecimal baseFee,
            BigDecimal includedKilometers,
            double billableKilometers,
            BigDecimal additionalDistanceFee,
            BigDecimal discount,
            BigDecimal finalFee,
            String currency,
            String routingProvider) {
    }
}
