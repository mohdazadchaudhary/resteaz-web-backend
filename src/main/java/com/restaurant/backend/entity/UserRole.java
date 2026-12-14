package com.restaurant.backend.entity;

/**
 * Staff roles. ADMIN manages people, payroll, users and settings; MANAGER runs
 * daily operations; KITCHEN works the order queue.
 */
public enum UserRole {
    ADMIN,
    MANAGER,
    KITCHEN
}
