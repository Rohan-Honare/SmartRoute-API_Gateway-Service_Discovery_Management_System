package com.smartroute.order.service;

import com.smartroute.order.dto.InternalOrderResponse;
import com.smartroute.order.entity.Order;
import com.smartroute.order.entity.OrderStatus;
import com.smartroute.order.exception.BadRequestException;
import com.smartroute.order.exception.ConflictException;
import com.smartroute.order.exception.ResourceNotFoundException;
import com.smartroute.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Logic behind /internal/orders, called by payment-service. Here a plain @Transactional is fine
 * because only this service's own database is touched.
 */
@Service
public class InternalOrderService {

    private static final Logger log = LoggerFactory.getLogger(InternalOrderService.class);

    private final OrderRepository orderRepository;

    public InternalOrderService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    @Transactional(readOnly = true)
    public InternalOrderResponse getOrder(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order " + orderId + " not found"));
        return InternalOrderResponse.from(order);
    }

    /** Applies PAID or PAYMENT_FAILED and stores the payment id; invalid transitions give 409. */
    @Transactional
    public void applyPaymentResult(Long orderId, OrderStatus result, Long paymentId) {
        if (result != OrderStatus.PAID && result != OrderStatus.PAYMENT_FAILED) {
            throw new BadRequestException("Payment result status must be PAID or PAYMENT_FAILED");
        }
        Order order = orderRepository.findWithLockById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order " + orderId + " not found"));
        OrderStatus current = order.getStatus();
        if (!current.canTransitionTo(result)) {
            throw new ConflictException("Cannot change order status from " + current + " to " + result);
        }
        order.setStatus(result);
        order.setPaymentId(paymentId);
        log.info("Order {} payment result {} (payment {})", orderId, result, paymentId);
    }
}
