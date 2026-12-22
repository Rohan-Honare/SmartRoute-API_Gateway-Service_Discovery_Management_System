package com.smartroute.payment.repository;

import com.smartroute.payment.entity.Payment;
import com.smartroute.payment.entity.PaymentStatus;
import org.springframework.data.jpa.domain.Specification;

/** Small reusable filters that can be combined with {@code and(...)}. */
public final class PaymentSpecifications {

    private PaymentSpecifications() {
    }

    /** Matches every row; the starting point when filters are optional. */
    public static Specification<Payment> all() {
        return (root, query, cb) -> cb.conjunction();
    }

    public static Specification<Payment> hasUser(Long userId) {
        return (root, query, cb) -> cb.equal(root.get("userId"), userId);
    }

    public static Specification<Payment> hasStatus(PaymentStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<Payment> hasOrder(Long orderId) {
        return (root, query, cb) -> cb.equal(root.get("orderId"), orderId);
    }
}
