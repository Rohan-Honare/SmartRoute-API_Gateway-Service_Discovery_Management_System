package com.smartroute.payment.controller;

import com.smartroute.payment.dto.PageResponse;
import com.smartroute.payment.dto.PaymentRequest;
import com.smartroute.payment.dto.PaymentResponse;
import com.smartroute.payment.entity.PaymentStatus;
import com.smartroute.payment.security.AuthenticatedUser;
import com.smartroute.payment.service.PaymentService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST API of the payment-service. The caller's identity always comes from the validated JWT
 * (subject = user id), never from request parameters. The ADMIN-only list endpoint is also
 * enforced by the security filter chain.
 */
@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    /** 201 for a new payment, 200 when an idempotent replay returns the stored payment. */
    @PostMapping
    public ResponseEntity<PaymentResponse> createPayment(
            @Valid @RequestBody PaymentRequest request,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication) {
        AuthenticatedUser user = AuthenticatedUser.of(jwt, authentication);
        PaymentService.CreatePaymentResult result = paymentService.createPayment(user.id(), request, idempotencyKey);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.payment());
    }

    @GetMapping("/my")
    public PageResponse<PaymentResponse> myPayments(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication) {
        AuthenticatedUser user = AuthenticatedUser.of(jwt, authentication);
        return paymentService.listMyPayments(user.id(), status, page, size, sort);
    }

    @GetMapping("/order/{orderId}")
    public List<PaymentResponse> paymentsByOrder(
            @PathVariable Long orderId,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication) {
        AuthenticatedUser user = AuthenticatedUser.of(jwt, authentication);
        return paymentService.getPaymentsByOrder(orderId, user.id(), user.admin());
    }

    @GetMapping("/{id}")
    public PaymentResponse getPayment(
            @PathVariable Long id,
            @AuthenticationPrincipal Jwt jwt,
            Authentication authentication) {
        AuthenticatedUser user = AuthenticatedUser.of(jwt, authentication);
        return paymentService.getPayment(id, user.id(), user.admin());
    }

    /** ADMIN only (security chain). */
    @GetMapping
    public PageResponse<PaymentResponse> listAll(
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) Long orderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String sort) {
        return paymentService.listAllPayments(status, orderId, page, size, sort);
    }
}
