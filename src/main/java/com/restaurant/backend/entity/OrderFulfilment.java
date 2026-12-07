package com.restaurant.backend.entity;

/**
 * How an order is fulfilled. DINE_IN requires a scanned table QR code;
 * DELIVERY requires a destination address and coordinates; PICKUP requires a
 * restaurant.
 */
public enum OrderFulfilment {
    DINE_IN,
    DELIVERY,
    PICKUP
}
