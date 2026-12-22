package com.restaurant.backend.service;

import com.restaurant.backend.dto.OfferDtos.OfferRequest;
import com.restaurant.backend.dto.OfferDtos.OfferResponse;
import com.restaurant.backend.dto.OfferDtos.OfferValidationRequest;
import com.restaurant.backend.dto.OfferDtos.OfferValidationResponse;
import com.restaurant.backend.entity.Offer;
import com.restaurant.backend.entity.OfferType;
import com.restaurant.backend.entity.OrderFulfilment;
import com.restaurant.backend.repository.OfferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Offer administration plus the discount calculation used by checkout.
 * Discounts apply to the food subtotal (percentage/flat) or the delivery fee
 * (free delivery) and are always capped so the order never becomes negative.
 */
@Service
public class OfferService {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final Pattern CODE_PATTERN = Pattern.compile("[A-Z0-9_-]{3,40}");

    private final OfferRepository offerRepository;
    private final AuditLogService auditLogService;

    public OfferService(OfferRepository offerRepository, AuditLogService auditLogService) {
        this.offerRepository = offerRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<OfferResponse> getOffers() {
        return offerRepository.findAll().stream().map(this::mapOffer).toList();
    }

    @Transactional(readOnly = true)
    public OfferResponse getOffer(Long id) {
        return mapOffer(findOffer(id));
    }

    @Transactional
    public OfferResponse createOffer(OfferRequest request) {
        Offer offer = new Offer();
        applyRequest(offer, request, null);
        Offer saved = offerRepository.save(offer);
        auditLogService.record("CREATE", "OFFER", saved.getId(), saved.getCode());
        return mapOffer(saved);
    }

    @Transactional
    public OfferResponse updateOffer(Long id, OfferRequest request) {
        Offer offer = findOffer(id);
        applyRequest(offer, request, id);
        Offer saved = offerRepository.save(offer);
        auditLogService.record("UPDATE", "OFFER", saved.getId(), saved.getCode());
        return mapOffer(saved);
    }

    @Transactional
    public OfferResponse updateStatus(Long id, Boolean active) {
        if (active == null) {
            throw new IllegalArgumentException("Active flag is required");
        }
        Offer offer = findOffer(id);
        offer.setActive(active);
        Offer saved = offerRepository.save(offer);
        auditLogService.record(active ? "ACTIVATE" : "DEACTIVATE", "OFFER", saved.getId(), saved.getCode());
        return mapOffer(saved);
    }

    @Transactional
    public void deleteOffer(Long id) {
        Offer offer = findOffer(id);
        if (offer.getUsedCount() > 0) {
            throw new IllegalStateException(
                    "This offer has redemptions; deactivate it instead of deleting it");
        }
        offerRepository.delete(offer);
        auditLogService.record("DELETE", "OFFER", id, offer.getCode());
    }

    @Transactional(readOnly = true)
    public OfferValidationResponse validateOffer(OfferValidationRequest request) {
        if (request == null || request.code() == null || request.code().isBlank()) {
            return new OfferValidationResponse(false, "", null, null, BigDecimal.ZERO,
                    "Enter an offer code");
        }
        OrderFulfilment fulfilment = parseFulfilment(request.fulfilment());
        try {
            DiscountCalculation calculation = calculate(
                    request.code(),
                    request.orderSubtotal() == null ? BigDecimal.ZERO : request.orderSubtotal(),
                    request.deliveryFee() == null ? BigDecimal.ZERO : request.deliveryFee(),
                    fulfilment);
            Offer offer = calculation.offer();
            return new OfferValidationResponse(true, offer.getCode(), offer.getName(),
                    offer.getType().name(), calculation.discount(), "Offer applied");
        } catch (IllegalArgumentException exception) {
            return new OfferValidationResponse(false, normalizeCode(request.code()),
                    null, null, BigDecimal.ZERO, exception.getMessage());
        }
    }

    /**
     * Validates an offer for an order and returns the discount. No side effects;
     * call {@link #markUsed(Offer)} once the order is persisted.
     */
    @Transactional(readOnly = true)
    public DiscountCalculation calculate(String code, BigDecimal subtotal,
                                         BigDecimal deliveryFee, OrderFulfilment fulfilment) {
        Offer offer = offerRepository.findByCode(normalizeCode(code))
                .orElseThrow(() -> new IllegalArgumentException("Invalid offer code"));
        LocalDate today = LocalDate.now();
        if (!offer.isActive()) {
            throw new IllegalArgumentException("This offer is not active");
        }
        if (offer.getValidFrom() != null && today.isBefore(offer.getValidFrom())) {
            throw new IllegalArgumentException("This offer is not valid yet");
        }
        if (offer.getValidTo() != null && today.isAfter(offer.getValidTo())) {
            throw new IllegalArgumentException("This offer has expired");
        }
        if (offer.getUsageLimit() != null && offer.getUsedCount() >= offer.getUsageLimit()) {
            throw new IllegalArgumentException("This offer has reached its usage limit");
        }
        BigDecimal safeSubtotal = subtotal == null ? BigDecimal.ZERO : subtotal;
        if (safeSubtotal.compareTo(offer.getMinimumOrderAmount()) < 0) {
            throw new IllegalArgumentException("A minimum order of ₹"
                    + offer.getMinimumOrderAmount().stripTrailingZeros().toPlainString()
                    + " is required for this offer");
        }
        OrderFulfilment effectiveFulfilment = fulfilment == null ? OrderFulfilment.DINE_IN : fulfilment;
        if (offer.getApplicableFulfilment() != null
                && offer.getApplicableFulfilment() != effectiveFulfilment) {
            throw new IllegalArgumentException("This offer is only valid for "
                    + offer.getApplicableFulfilment() + " orders");
        }
        BigDecimal safeDeliveryFee = deliveryFee == null ? BigDecimal.ZERO : deliveryFee;
        if (offer.getType() == OfferType.FREE_DELIVERY && safeDeliveryFee.signum() <= 0) {
            throw new IllegalArgumentException(
                    "Free delivery offers are only valid for delivery orders with a fee");
        }
        BigDecimal discount = discountFor(offer, safeSubtotal, safeDeliveryFee);
        if (discount.signum() <= 0) {
            throw new IllegalArgumentException("This offer gives no discount for this order");
        }
        return new DiscountCalculation(offer, discount);
    }

    @Transactional
    public void markUsed(Offer offer) {
        if (offer == null) {
            return;
        }
        offer.setUsedCount(offer.getUsedCount() + 1);
        offerRepository.save(offer);
    }

    private BigDecimal discountFor(Offer offer, BigDecimal subtotal, BigDecimal deliveryFee) {
        BigDecimal discount = switch (offer.getType()) {
            case PERCENTAGE -> subtotal.multiply(offer.getValue())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            case FLAT_AMOUNT -> offer.getValue();
            case FREE_DELIVERY -> deliveryFee;
        };
        if (offer.getMaximumDiscount() != null
                && discount.compareTo(offer.getMaximumDiscount()) > 0) {
            discount = offer.getMaximumDiscount();
        }
        return discount.min(subtotal.add(deliveryFee))
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
    }

    private Offer findOffer(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("Offer ID is required");
        }
        return offerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found with id: " + id));
    }

    private void applyRequest(Offer offer, OfferRequest request, Long currentId) {
        if (request == null) {
            throw new IllegalArgumentException("Offer request is required");
        }
        String code = normalizeCode(request.code());
        if (!CODE_PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException(
                    "Offer code must be 3-40 characters using letters, digits, '-' or '_'");
        }
        offerRepository.findByCode(code).ifPresent(existing -> {
            if (currentId == null || !existing.getId().equals(currentId)) {
                throw new IllegalStateException("Offer code already exists: " + code);
            }
        });
        String name = request.name() == null ? "" : request.name().trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("Offer name is required");
        }
        OfferType type;
        try {
            type = OfferType.valueOf(request.type() == null
                    ? "PERCENTAGE" : request.type().trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported offer type: " + request.type());
        }
        BigDecimal value = request.value() == null ? BigDecimal.ZERO : request.value();
        if (value.signum() <= 0) {
            throw new IllegalArgumentException("Offer value must be positive");
        }
        if (type == OfferType.PERCENTAGE && value.compareTo(HUNDRED) > 0) {
            throw new IllegalArgumentException("A percentage offer cannot exceed 100");
        }
        BigDecimal minimumOrderAmount = request.minimumOrderAmount() == null
                ? BigDecimal.ZERO : request.minimumOrderAmount();
        if (minimumOrderAmount.signum() < 0) {
            throw new IllegalArgumentException("Minimum order amount must be zero or positive");
        }
        if (request.maximumDiscount() != null && request.maximumDiscount().signum() < 0) {
            throw new IllegalArgumentException("Maximum discount must be zero or positive");
        }
        if (request.validFrom() != null && request.validTo() != null
                && request.validFrom().isAfter(request.validTo())) {
            throw new IllegalArgumentException("The offer start date must be before the end date");
        }
        if (request.usageLimit() != null && request.usageLimit() <= 0) {
            throw new IllegalArgumentException("Usage limit must be positive (omit it for unlimited)");
        }
        offer.setCode(code);
        offer.setName(name);
        offer.setDescription(request.description() == null ? null : request.description().trim());
        offer.setType(type);
        offer.setValue(value);
        offer.setMinimumOrderAmount(minimumOrderAmount);
        offer.setMaximumDiscount(request.maximumDiscount());
        offer.setValidFrom(request.validFrom());
        offer.setValidTo(request.validTo());
        offer.setUsageLimit(request.usageLimit());
        offer.setActive(request.active() == null || request.active());
        offer.setApplicableFulfilment(parseFulfilment(request.applicableFulfilment()));
    }

    private OrderFulfilment parseFulfilment(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return OrderFulfilment.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Unsupported fulfilment: " + value);
        }
    }

    private String normalizeCode(String code) {
        return code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
    }

    private OfferResponse mapOffer(Offer offer) {
        return new OfferResponse(
                offer.getId(),
                offer.getCode(),
                offer.getName(),
                offer.getDescription(),
                offer.getType().name(),
                offer.getValue(),
                offer.getMinimumOrderAmount(),
                offer.getMaximumDiscount(),
                offer.getValidFrom(),
                offer.getValidTo(),
                offer.isActive(),
                offer.getUsageLimit(),
                offer.getUsedCount(),
                offer.getApplicableFulfilment() == null ? null : offer.getApplicableFulfilment().name(),
                offer.getCreatedAt(),
                offer.getUpdatedAt());
    }

    public record DiscountCalculation(Offer offer, BigDecimal discount) {
    }
}
