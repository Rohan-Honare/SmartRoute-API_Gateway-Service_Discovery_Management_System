package com.smartroute.payment.dto;

import com.smartroute.payment.entity.Payment;
import com.smartroute.payment.entity.PaymentMethod;
import com.smartroute.payment.entity.PaymentStatus;

import java.math.BigDecimal;
import java.time.Instant;

/** Public view of a payment (contract section 11). */
public record PaymentResponse(
        Long id,
        Long orderId,
        Long userId,
        BigDecimal amount,
        String currency,
        PaymentMethod method,
        PaymentStatus status,
        String transactionReference,
        String failureReason,
        String idempotencyKey,
        Instant createdAt) {

    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(
                p.getId(),
                p.getOrderId(),
                p.getUserId(),
                p.getAmount(),
                p.getCurrency(),
                p.getMethod(),
                p.getStatus(),
                p.getTransactionReference(),
                p.getFailureReason(),
                p.getIdempotencyKey(),
                p.getCreatedAt());
    }
}
