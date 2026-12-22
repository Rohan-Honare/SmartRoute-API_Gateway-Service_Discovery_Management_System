package com.smartroute.payment.dto;

/** Body sent to order-service PUT /internal/orders/{id}/payment-result. status is PAID or PAYMENT_FAILED. */
public record PaymentResultRequest(String status, Long paymentId) {
}
