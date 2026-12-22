package com.smartroute.order.entity;

import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/** Checks every (from, to) pair against the transition table of the contract. */
class OrderStatusTest {

    private static Map<OrderStatus, Set<OrderStatus>> expected() {
        Map<OrderStatus, Set<OrderStatus>> table = new EnumMap<>(OrderStatus.class);
        table.put(OrderStatus.CREATED,
                EnumSet.of(OrderStatus.PAID, OrderStatus.PAYMENT_FAILED, OrderStatus.CANCELLED));
        table.put(OrderStatus.PAYMENT_FAILED,
                EnumSet.of(OrderStatus.PAID, OrderStatus.PAYMENT_FAILED, OrderStatus.CANCELLED));
        table.put(OrderStatus.PAID, EnumSet.of(OrderStatus.SHIPPED));
        table.put(OrderStatus.SHIPPED, EnumSet.of(OrderStatus.DELIVERED));
        table.put(OrderStatus.DELIVERED, EnumSet.noneOf(OrderStatus.class));
        table.put(OrderStatus.CANCELLED, EnumSet.noneOf(OrderStatus.class));
        return table;
    }

    @Test
    void everyPairMatchesTheTransitionTable() {
        Map<OrderStatus, Set<OrderStatus>> table = expected();
        for (OrderStatus from : OrderStatus.values()) {
            for (OrderStatus to : OrderStatus.values()) {
                assertEquals(table.get(from).contains(to), from.canTransitionTo(to),
                        "transition " + from + " -> " + to);
            }
        }
    }

    @Test
    void finalStatusesAllowNothing() {
        assertFalse(OrderStatus.DELIVERED.canTransitionTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.CANCELLED.canTransitionTo(OrderStatus.CREATED));
    }

    @Test
    void nullTargetIsNotAllowed() {
        assertFalse(OrderStatus.CREATED.canTransitionTo(null));
    }
}
