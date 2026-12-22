package com.smartroute.order.service;

import com.smartroute.order.client.ProductClient;
import com.smartroute.order.dto.ItemQuantity;
import com.smartroute.order.dto.OrderCreateRequest;
import com.smartroute.order.dto.OrderItemRequest;
import com.smartroute.order.dto.OrderResponse;
import com.smartroute.order.dto.PageResponse;
import com.smartroute.order.dto.ReserveResponse;
import com.smartroute.order.dto.ReservedItem;
import com.smartroute.order.entity.Order;
import com.smartroute.order.entity.OrderItem;
import com.smartroute.order.entity.OrderStatus;
import com.smartroute.order.exception.BadRequestException;
import com.smartroute.order.exception.ConflictException;
import com.smartroute.order.exception.ForbiddenException;
import com.smartroute.order.exception.ResourceNotFoundException;
import com.smartroute.order.exception.ServiceUnavailableException;
import com.smartroute.order.repository.OrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Business logic for orders.
 *
 * WHY @Transactional CANNOT SPAN TWO SERVICES: a database transaction belongs to ONE connection to
 * ONE database. Stock lives in product_db (product-service), orders live in order_db (this
 * service). A rollback here cannot undo the stock change already committed there. So creating an
 * order is a small saga:
 *   1. reserve stock over HTTP (product-service commits it in its own transaction),
 *   2. save the order in a local transaction (TransactionTemplate, so the transaction covers only
 *      the database work and not the slow HTTP call),
 *   3. if step 2 fails, run a COMPENSATING action: call release to add the stock back.
 * The compensation is best effort; if it fails too, it is logged for manual reconciliation.
 * Cancelling works the other way round: the status change is committed first, then stock is
 * released after commit, so we never release stock for an order that is not really cancelled.
 *
 * Status changes load the order with a pessimistic lock so concurrent changes (for example a
 * cancel and a payment result) are serialised.
 */
@Service
public class OrderService {

    public static final String CURRENCY = "INR";
    public static final Set<String> ADMIN_SORT_FIELDS = Set.of("id", "createdAt", "totalAmount", "status");

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt")
            .and(Sort.by(Sort.Direction.DESC, "id"));
    private static final Set<OrderStatus> ADMIN_SETTABLE = Set.of(
            OrderStatus.SHIPPED, OrderStatus.DELIVERED, OrderStatus.CANCELLED);

    private final OrderRepository orderRepository;
    private final ProductClient productClient;
    private final TransactionTemplate transactionTemplate;

    public OrderService(OrderRepository orderRepository, ProductClient productClient,
                        PlatformTransactionManager transactionManager) {
        this.orderRepository = orderRepository;
        this.productClient = productClient;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** Creates an order: reserve stock, persist locally, compensate if persisting fails. */
    public OrderResponse create(Long userId, String userEmail, OrderCreateRequest request) {
        Map<Long, Integer> merged = new LinkedHashMap<>();
        for (OrderItemRequest item : request.items()) {
            merged.merge(item.productId(), item.quantity(), Integer::sum);
        }
        List<ItemQuantity> reservation = new ArrayList<>();
        for (Map.Entry<Long, Integer> entry : merged.entrySet()) {
            reservation.add(new ItemQuantity(entry.getKey(), entry.getValue()));
        }

        // Step 1: remote call. If it fails nothing was reserved, so there is nothing to undo.
        ReserveResponse reserved = productClient.reserve(reservation);

        try {
            // Step 2: local transaction only around the database work.
            OrderResponse response = transactionTemplate.execute(status -> {
                Order order = buildOrder(userId, userEmail, request.shippingAddress(), merged, reserved);
                Order saved = orderRepository.save(order);
                return OrderResponse.from(saved);
            });
            log.info("Order {} created for user {} with {} line(s)", response == null ? null : response.id(),
                    userId, merged.size());
            return response;
        } catch (RuntimeException ex) {
            // Step 3: compensating action.
            log.error("Saving the order failed after stock was reserved for user {}; releasing stock", userId, ex);
            releaseQuietly(reservation);
            throw ex;
        }
    }

    /** Owner or admin may cancel an order that is CREATED or PAYMENT_FAILED; stock is released. */
    public OrderResponse cancel(Long orderId, Long callerId, boolean admin) {
        return changeStatus(orderId, OrderStatus.CANCELLED, callerId, admin);
    }

    /** Admin status update (SHIPPED, DELIVERED or CANCELLED only). */
    public OrderResponse updateStatus(Long orderId, OrderStatus newStatus) {
        if (newStatus == null || !ADMIN_SETTABLE.contains(newStatus)) {
            throw new BadRequestException("Status must be one of SHIPPED, DELIVERED, CANCELLED");
        }
        return changeStatus(orderId, newStatus, null, true);
    }

    @Transactional(readOnly = true)
    public OrderResponse getById(Long orderId, Long callerId, boolean admin) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order " + orderId + " not found"));
        assertAccess(order, callerId, admin);
        return OrderResponse.from(order);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listMine(Long userId, OrderStatus status, int page, int size) {
        Pageable pageable = PageableFactory.of(page, size, null, ADMIN_SORT_FIELDS, NEWEST_FIRST);
        Page<Order> result = status == null
                ? orderRepository.findByUserId(userId, pageable)
                : orderRepository.findByUserIdAndStatus(userId, status, pageable);
        return PageResponse.of(result, OrderResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<OrderResponse> listAll(OrderStatus status, Long userId, int page, int size, String sort) {
        Pageable pageable = PageableFactory.of(page, size, sort, ADMIN_SORT_FIELDS, NEWEST_FIRST);
        Page<Order> result;
        if (userId != null && status != null) {
            result = orderRepository.findByUserIdAndStatus(userId, status, pageable);
        } else if (userId != null) {
            result = orderRepository.findByUserId(userId, pageable);
        } else if (status != null) {
            result = orderRepository.findByStatus(status, pageable);
        } else {
            result = orderRepository.findAll(pageable);
        }
        return PageResponse.of(result, OrderResponse::from);
    }

    private OrderResponse changeStatus(Long orderId, OrderStatus target, Long callerId, boolean admin) {
        StatusChange change = transactionTemplate.execute(status -> {
            Order order = orderRepository.findWithLockById(orderId)
                    .orElseThrow(() -> new ResourceNotFoundException("Order " + orderId + " not found"));
            assertAccess(order, callerId, admin);
            OrderStatus current = order.getStatus();
            if (!current.canTransitionTo(target)) {
                throw new ConflictException("Cannot change order status from " + current + " to " + target);
            }
            order.setStatus(target);
            // Flush now so @PreUpdate runs and updatedAt is correct in the response.
            orderRepository.saveAndFlush(order);
            List<ItemQuantity> toRelease = new ArrayList<>();
            if (target == OrderStatus.CANCELLED) {
                for (OrderItem item : order.getItems()) {
                    toRelease.add(new ItemQuantity(item.getProductId(), item.getQuantity()));
                }
            }
            return new StatusChange(OrderResponse.from(order), toRelease);
        });
        if (change == null) {
            throw new IllegalStateException("Status change produced no result");
        }
        log.info("Order {} moved to {}", orderId, target);
        // The transaction is committed here. Only now is it safe to give the stock back.
        if (!change.toRelease().isEmpty()) {
            try {
                productClient.release(change.toRelease());
            } catch (RuntimeException ex) {
                log.error("Order {} is cancelled but stock release failed; manual reconciliation needed: {}",
                        orderId, ex.getMessage());
            }
        }
        return change.response();
    }

    private Order buildOrder(Long userId, String userEmail, String shippingAddress, Map<Long, Integer> merged,
                             ReserveResponse reserved) {
        Map<Long, ReservedItem> byProduct = new HashMap<>();
        if (reserved != null && reserved.items() != null) {
            for (ReservedItem item : reserved.items()) {
                byProduct.put(item.productId(), item);
            }
        }
        Order order = new Order();
        order.setUserId(userId);
        order.setUserEmail(userEmail);
        order.setStatus(OrderStatus.CREATED);
        order.setCurrency(CURRENCY);
        order.setShippingAddress(shippingAddress);
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<Long, Integer> entry : merged.entrySet()) {
            ReservedItem product = byProduct.get(entry.getKey());
            if (product == null || product.unitPrice() == null) {
                throw new ServiceUnavailableException("Product service returned an incomplete reservation");
            }
            int quantity = entry.getValue();
            BigDecimal unitPrice = product.unitPrice().setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
            OrderItem line = new OrderItem();
            line.setProductId(entry.getKey());
            line.setProductName(product.productName());
            line.setUnitPrice(unitPrice);
            line.setQuantity(quantity);
            line.setLineTotal(lineTotal);
            order.addItem(line);
            total = total.add(lineTotal);
        }
        order.setTotalAmount(total.setScale(2, RoundingMode.HALF_UP));
        return order;
    }

    private void releaseQuietly(List<ItemQuantity> items) {
        try {
            productClient.release(items);
            log.info("Compensation done: stock released for {} product(s)", items.size());
        } catch (RuntimeException ex) {
            log.error("Compensation FAILED, stock stays reserved and needs manual reconciliation. Items: {}. Cause: {}",
                    items, ex.getMessage());
        }
    }

    private void assertAccess(Order order, Long callerId, boolean admin) {
        if (!admin && (callerId == null || !callerId.equals(order.getUserId()))) {
            throw new ForbiddenException("You do not have access to this order");
        }
    }

    /** Result of a status change: the response plus the stock to give back after commit. */
    private record StatusChange(OrderResponse response, List<ItemQuantity> toRelease) {
    }
}
