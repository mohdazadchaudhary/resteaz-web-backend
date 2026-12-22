package com.restaurant.backend.controller;

import com.restaurant.backend.dto.OfferDtos.OfferRequest;
import com.restaurant.backend.dto.OfferDtos.OfferResponse;
import com.restaurant.backend.dto.OfferDtos.OfferStatusRequest;
import com.restaurant.backend.service.OfferService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin/offers")
@CrossOrigin(origins = "*")
public class AdminOfferController {

    private final OfferService offerService;

    public AdminOfferController(OfferService offerService) {
        this.offerService = offerService;
    }

    @GetMapping
    public List<OfferResponse> getOffers() {
        return offerService.getOffers();
    }

    @GetMapping("/{id}")
    public OfferResponse getOffer(@PathVariable Long id) {
        return offerService.getOffer(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OfferResponse createOffer(@RequestBody OfferRequest request) {
        return offerService.createOffer(request);
    }

    @PutMapping("/{id}")
    public OfferResponse updateOffer(@PathVariable Long id, @RequestBody OfferRequest request) {
        return offerService.updateOffer(id, request);
    }

    @PatchMapping("/{id}/status")
    public OfferResponse updateStatus(@PathVariable Long id,
                                      @RequestBody OfferStatusRequest request) {
        return offerService.updateStatus(id, request == null ? null : request.active());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteOffer(@PathVariable Long id) {
        offerService.deleteOffer(id);
        return ResponseEntity.noContent().build();
    }
}
