package com.smartroute.order.entity;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle of an order. The allowed moves are kept in one place (this enum) so that the user
 * API, the admin API and the internal payment callback all obey the same rules.
 *
 * CREATED -> PAID | PAYMENT_FAILED | CANCELLED
 * PAYMENT_FAILED -> PAID | PAYMENT_FAILED | CANCELLED
 * PAID -> SHIPPED
 * SHIPPED -> DELIVERED
 * DELIVERED and CANCELLED are final.
 */
public enum OrderStatus {
    CREATED,
    PAID,
    PAYMENT_FAILED,
    SHIPPED,
    DELIVERED,
    CANCELLED;

    /** Statuses this status may move to. */
    public Set<OrderStatus> allowedTargets() {
        return switch (this) {
            case CREATED -> EnumSet.of(PAID, PAYMENT_FAILED, CANCELLED);
            case PAYMENT_FAILED -> EnumSet.of(PAID, PAYMENT_FAILED, CANCELLED);
            case PAID -> EnumSet.of(SHIPPED);
            case SHIPPED -> EnumSet.of(DELIVERED);
            case DELIVERED, CANCELLED -> EnumSet.noneOf(OrderStatus.class);
        };
    }

    public boolean canTransitionTo(OrderStatus next) {
        return next != null && allowedTargets().contains(next);
    }
}
