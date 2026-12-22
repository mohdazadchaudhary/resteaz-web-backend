package com.restaurant.backend.service;

import com.restaurant.backend.dto.OfferDtos.OfferValidationRequest;
import com.restaurant.backend.dto.OfferDtos.OfferValidationResponse;
import com.restaurant.backend.entity.Offer;
import com.restaurant.backend.entity.OfferType;
import com.restaurant.backend.entity.OrderFulfilment;
import com.restaurant.backend.repository.OfferRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OfferServiceTest {

    private OfferRepository offerRepository;
    private OfferService offerService;

    @BeforeEach
    void setUp() {
        offerRepository = mock(OfferRepository.class);
        offerService = new OfferService(offerRepository, mock(AuditLogService.class));
        when(offerRepository.save(any(Offer.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void percentageDiscountIsCappedByMaximumDiscount() {
        Offer offer = offer("SAVE10", OfferType.PERCENTAGE, "10", "50");
        when(offerRepository.findByCode("SAVE10")).thenReturn(Optional.of(offer));

        OfferService.DiscountCalculation result = offerService.calculate(
                "save10", new BigDecimal("1000"), BigDecimal.ZERO, OrderFulfilment.DINE_IN);

        assertEquals(0, new BigDecimal("50.00").compareTo(result.discount()));
    }

    @Test
    void flatDiscountNeverExceedsTheSubtotal() {
        Offer offer = offer("FLAT200", OfferType.FLAT_AMOUNT, "200", null);
        when(offerRepository.findByCode("FLAT200")).thenReturn(Optional.of(offer));

        OfferService.DiscountCalculation result = offerService.calculate(
                "FLAT200", new BigDecimal("150"), BigDecimal.ZERO, OrderFulfilment.PICKUP);

        assertEquals(0, new BigDecimal("150.00").compareTo(result.discount()));
    }

    @Test
    void rejectsOrdersUnderTheMinimumAmount() {
        Offer offer = offer("MIN500", OfferType.FLAT_AMOUNT, "50", null);
        offer.setMinimumOrderAmount(new BigDecimal("500"));
        when(offerRepository.findByCode("MIN500")).thenReturn(Optional.of(offer));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> offerService.calculate("MIN500", new BigDecimal("100"),
                        BigDecimal.ZERO, OrderFulfilment.DINE_IN));
        assertTrue(exception.getMessage().contains("minimum order"));
    }

    @Test
    void rejectsExpiredOffers() {
        Offer offer = offer("OLD", OfferType.FLAT_AMOUNT, "10", null);
        offer.setValidTo(LocalDate.now().minusDays(1));
        when(offerRepository.findByCode("OLD")).thenReturn(Optional.of(offer));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> offerService.calculate("OLD", new BigDecimal("100"),
                        BigDecimal.ZERO, OrderFulfilment.DINE_IN));
        assertTrue(exception.getMessage().contains("expired"));
    }

    @Test
    void rejectsOffersAtTheirUsageLimit() {
        Offer offer = offer("LIMITED", OfferType.FLAT_AMOUNT, "10", null);
        offer.setUsageLimit(5);
        offer.setUsedCount(5);
        when(offerRepository.findByCode("LIMITED")).thenReturn(Optional.of(offer));

        assertThrows(IllegalArgumentException.class, () -> offerService.calculate(
                "LIMITED", new BigDecimal("100"), BigDecimal.ZERO, OrderFulfilment.DINE_IN));
    }

    @Test
    void freeDeliveryDiscountsOnlyTheDeliveryFee() {
        Offer offer = offer("FREEDEL", OfferType.FREE_DELIVERY, "1", null);
        when(offerRepository.findByCode("FREEDEL")).thenReturn(Optional.of(offer));

        OfferService.DiscountCalculation result = offerService.calculate(
                "FREEDEL", new BigDecimal("200"), new BigDecimal("35"), OrderFulfilment.DELIVERY);
        assertEquals(0, new BigDecimal("35.00").compareTo(result.discount()));

        assertThrows(IllegalArgumentException.class, () -> offerService.calculate(
                "FREEDEL", new BigDecimal("200"), BigDecimal.ZERO, OrderFulfilment.DINE_IN));
    }

    @Test
    void validationReturnsAReasonInsteadOfThrowing() {
        Offer offer = offer("OFF", OfferType.FLAT_AMOUNT, "10", null);
        offer.setActive(false);
        when(offerRepository.findByCode("OFF")).thenReturn(Optional.of(offer));

        OfferValidationResponse response = offerService.validateOffer(new OfferValidationRequest(
                "off", new BigDecimal("100"), BigDecimal.ZERO, "DINE_IN"));

        assertFalse(response.valid());
        assertEquals("OFF", response.code());
        assertTrue(response.message().contains("not active"));
    }

    @Test
    void markUsedIncrementsTheRedemptionCount() {
        Offer offer = offer("SAVE10", OfferType.PERCENTAGE, "10", null);
        offer.setUsedCount(2);

        offerService.markUsed(offer);

        assertEquals(3, offer.getUsedCount());
        verify(offerRepository).save(offer);
    }

    private Offer offer(String code, OfferType type, String value, String maximumDiscount) {
        Offer offer = new Offer();
        offer.setId(1L);
        offer.setCode(code);
        offer.setName(code + " offer");
        offer.setType(type);
        offer.setValue(new BigDecimal(value));
        offer.setActive(true);
        offer.setMaximumDiscount(maximumDiscount == null ? null : new BigDecimal(maximumDiscount));
        return offer;
    }
}
