package com.smartroute.order.controller;

import com.smartroute.order.dto.InternalOrderResponse;
import com.smartroute.order.dto.PaymentResultRequest;
import com.smartroute.order.service.InternalOrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Service-to-service API, guarded by InternalApiKeyFilter. The gateway never routes it. */
@RestController
@RequestMapping("/internal/orders")
public class InternalOrderController {

    private final InternalOrderService internalOrderService;

    public InternalOrderController(InternalOrderService internalOrderService) {
        this.internalOrderService = internalOrderService;
    }

    @GetMapping("/{id}")
    public InternalOrderResponse getOrder(@PathVariable Long id) {
        return internalOrderService.getOrder(id);
    }

    @PutMapping("/{id}/payment-result")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void paymentResult(@PathVariable Long id, @Valid @RequestBody PaymentResultRequest request) {
        internalOrderService.applyPaymentResult(id, request.status(), request.paymentId());
    }
}
