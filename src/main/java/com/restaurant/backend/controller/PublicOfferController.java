package com.restaurant.backend.controller;

import com.restaurant.backend.dto.OfferDtos.OfferValidationRequest;
import com.restaurant.backend.dto.OfferDtos.OfferValidationResponse;
import com.restaurant.backend.service.OfferService;
import org.springframework.web.bind.annotation.*;

/**
 * Public checkout preview for a discount code. Order creation revalidates it.
 */
@RestController
@RequestMapping("/api/offers")
@CrossOrigin(origins = "*")
public class PublicOfferController {

    private final OfferService offerService;

    public PublicOfferController(OfferService offerService) {
        this.offerService = offerService;
    }

    @PostMapping("/validate")
    public OfferValidationResponse validateOffer(
            @RequestBody(required = false) OfferValidationRequest request) {
        return offerService.validateOffer(request);
    }
}
