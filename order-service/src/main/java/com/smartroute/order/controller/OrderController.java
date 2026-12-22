package com.smartroute.order.controller;

import com.smartroute.order.dto.OrderCreateRequest;
import com.smartroute.order.dto.OrderResponse;
import com.smartroute.order.dto.OrderStatusUpdateRequest;
import com.smartroute.order.dto.PageResponse;
import com.smartroute.order.entity.OrderStatus;
import com.smartroute.order.security.CurrentUser;
import com.smartroute.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public order API (reached through the gateway). ADMIN-only paths are enforced in SecurityConfig. */
@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse create(@Valid @RequestBody OrderCreateRequest request,
                                @AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        CurrentUser user = CurrentUser.from(jwt, authentication);
        return orderService.create(user.id(), user.email(), request);
    }

    @GetMapping("/my")
    public PageResponse<OrderResponse> myOrders(@RequestParam(required = false) OrderStatus status,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size,
                                                @AuthenticationPrincipal Jwt jwt, Authentication authentication) {
        CurrentUser user = CurrentUser.from(jwt, authentication);
        return orderService.listMine(user.id(), status, page, size);
    }

    @GetMapping("/{id}")
    public OrderResponse getById(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt,
                                 Authentication authentication) {
        CurrentUser user = CurrentUser.from(jwt, authentication);
        return orderService.getById(id, user.id(), user.admin());
    }

    @PutMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt,
                                Authentication authentication) {
        CurrentUser user = CurrentUser.from(jwt, authentication);
        return orderService.cancel(id, user.id(), user.admin());
    }

    /** ADMIN only (SecurityConfig). */
    @GetMapping
    public PageResponse<OrderResponse> listAll(@RequestParam(required = false) OrderStatus status,
                                               @RequestParam(required = false) Long userId,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size,
                                               @RequestParam(required = false) String sort) {
        return orderService.listAll(status, userId, page, size, sort);
    }

    /** ADMIN only (SecurityConfig). */
    @PutMapping("/{id}/status")
    public OrderResponse updateStatus(@PathVariable Long id, @Valid @RequestBody OrderStatusUpdateRequest request) {
        return orderService.updateStatus(id, request.status());
    }
}
