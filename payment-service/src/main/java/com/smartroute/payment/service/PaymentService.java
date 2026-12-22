package com.smartroute.payment.service;

import com.smartroute.payment.client.OrderClient;
import com.smartroute.payment.dto.InternalOrderResponse;
import com.smartroute.payment.dto.PageResponse;
import com.smartroute.payment.dto.PaymentRequest;
import com.smartroute.payment.dto.PaymentResponse;
import com.smartroute.payment.dto.SimulatedOutcome;
import com.smartroute.payment.entity.Payment;
import com.smartroute.payment.entity.PaymentStatus;
import com.smartroute.payment.exception.BadRequestException;
import com.smartroute.payment.exception.ConflictException;
import com.smartroute.payment.exception.ForbiddenException;
import com.smartroute.payment.exception.ResourceNotFoundException;
import com.smartroute.payment.repository.PaymentRepository;
import com.smartroute.payment.repository.PaymentSpecifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Business logic of the payment-service.
 *
 * SIMULATION ONLY: no real payment gateway is called and no card numbers, CVVs or other
 * payment credentials are received, stored or logged. The outcome is simply SUCCESS unless
 * the caller asks for FAILURE, so the order workflow can be demonstrated safely.
 *
 * Idempotency: a client may send the same request twice (network retry, double click). If it
 * supplies an Idempotency-Key, the first request creates the payment and every repeat with the
 * same (user, key) returns the stored payment (HTTP 200) instead of charging again. The unique
 * index on (user_id, idempotency_key) protects against two identical requests racing each other.
 *
 * Transactions across services: the local database transaction only covers the payments table.
 * The call to order-service is an HTTP call that no database transaction can roll back. We call it
 * inside the local transaction, after the insert, so if it fails the payment row is rolled back
 * (client sees 503 and may retry with the same key). The remaining gap: if order-service accepts the
 * update but our commit then fails, the order is PAID without a payment row. Production systems close
 * this gap with a saga, an outbox table or reconciliation jobs; this project documents it instead.
 *
 * The transaction is managed with a TransactionTemplate rather than @Transactional so that a
 * unique-key violation can be caught outside the failed transaction and answered with the stored
 * payment (inside the same transaction the persistence session would already be unusable).
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> SORT_FIELDS = Set.of("id", "createdAt", "amount", "status");
    private static final String FAILURE_REASON = "Simulated payment failure";

    private final PaymentRepository paymentRepository;
    private final OrderClient orderClient;
    private final TransactionTemplate transactionTemplate;

    public PaymentService(PaymentRepository paymentRepository,
                          OrderClient orderClient,
                          PlatformTransactionManager transactionManager) {
        this.paymentRepository = paymentRepository;
        this.orderClient = orderClient;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    /** Result of a create call: the payment plus whether it is new (201) or a replay (200). */
    public record CreatePaymentResult(PaymentResponse payment, boolean created) {
    }

    /**
     * Pays an order. Deliberately not @Transactional as a whole: the remote order lookup must not
     * hold a database connection, and the write transaction is opened explicitly below.
     */
    public CreatePaymentResult createPayment(Long userId, PaymentRequest request, String headerIdempotencyKey) {
        String idempotencyKey = resolveIdempotencyKey(headerIdempotencyKey, request.idempotencyKey());

        // 1. Replay check first: a retry of a successful payment must return the stored result,
        //    even though the order is no longer in a payable state.
        if (idempotencyKey != null) {
            Optional<Payment> existing = paymentRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
            if (existing.isPresent()) {
                return replay(existing.get(), request);
            }
        }

        // 2. Order lookup, ownership and payable-state checks.
        InternalOrderResponse order = orderClient.getOrder(request.orderId());
        if (!userId.equals(order.userId())) {
            throw new ForbiddenException("You can only pay for your own orders");
        }
        if (!"CREATED".equals(order.status()) && !"PAYMENT_FAILED".equals(order.status())) {
            throw new ConflictException("Order " + order.id() + " cannot be paid in status " + order.status());
        }

        // 3. Simulate, save and notify order-service in one local transaction.
        try {
            Payment saved = transactionTemplate.execute(status ->
                    persistAndNotify(userId, request, order, idempotencyKey));
            if (saved == null) {
                throw new IllegalStateException("Payment transaction returned no result");
            }
            log.info("Payment {} for order {} by user {} finished with status {}",
                    saved.getId(), saved.getOrderId(), userId, saved.getStatus());
            return new CreatePaymentResult(PaymentResponse.from(saved), true);
        } catch (DataIntegrityViolationException ex) {
            // Lost the race against an identical request: its row exists now, return it.
            if (idempotencyKey != null) {
                Optional<Payment> winner = paymentRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey);
                if (winner.isPresent()) {
                    log.info("Idempotency race resolved for user {}: returning stored payment {}",
                            userId, winner.get().getId());
                    return replay(winner.get(), request);
                }
            }
            throw ex;
        }
    }

    /** Runs inside the transaction: insert first (gets the id), then tell order-service. */
    private Payment persistAndNotify(Long userId, PaymentRequest request,
                                     InternalOrderResponse order, String idempotencyKey) {
        boolean success = request.simulateOutcome() != SimulatedOutcome.FAILURE;

        Payment payment = new Payment();
        payment.setOrderId(order.id());
        payment.setUserId(userId);
        payment.setAmount(order.totalAmount());
        payment.setCurrency(order.currency() == null ? "INR" : order.currency());
        payment.setMethod(request.method());
        payment.setStatus(success ? PaymentStatus.SUCCESS : PaymentStatus.FAILED);
        payment.setTransactionReference("SIM-" + UUID.randomUUID());
        payment.setFailureReason(success ? null : FAILURE_REASON);
        payment.setIdempotencyKey(idempotencyKey);

        // saveAndFlush so the INSERT (and any unique violation) happens now, not at commit.
        Payment saved = paymentRepository.saveAndFlush(payment);

        // If this throws, the template rolls the insert back and the client gets 503/409.
        orderClient.reportPaymentResult(order.id(), saved.getStatus(), saved.getId());
        return saved;
    }

    private CreatePaymentResult replay(Payment existing, PaymentRequest request) {
        if (!existing.getOrderId().equals(request.orderId())) {
            throw new ConflictException("Idempotency key was already used for a different order");
        }
        log.info("Idempotent replay: returning stored payment {}", existing.getId());
        return new CreatePaymentResult(PaymentResponse.from(existing), false);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPayment(Long id, Long userId, boolean admin) {
        Payment payment = paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Payment " + id + " not found"));
        if (!admin && !payment.getUserId().equals(userId)) {
            throw new ForbiddenException("You can only view your own payments");
        }
        return PaymentResponse.from(payment);
    }

    @Transactional(readOnly = true)
    public List<PaymentResponse> getPaymentsByOrder(Long orderId, Long userId, boolean admin) {
        List<Payment> payments = paymentRepository.findByOrderIdOrderByCreatedAtDesc(orderId);
        // Payments are only ever created by the order owner, so one foreign row means foreign order.
        if (!admin && payments.stream().anyMatch(p -> !p.getUserId().equals(userId))) {
            throw new ForbiddenException("You can only view payments of your own orders");
        }
        return payments.stream().map(PaymentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> listMyPayments(Long userId, PaymentStatus status,
                                                        int page, int size, String sort) {
        Pageable pageable = buildPageable(page, size, sort);
        Specification<Payment> spec = PaymentSpecifications.hasUser(userId);
        if (status != null) {
            spec = spec.and(PaymentSpecifications.hasStatus(status));
        }
        Page<Payment> result = paymentRepository.findAll(spec, pageable);
        return PageResponse.from(result, PaymentResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<PaymentResponse> listAllPayments(PaymentStatus status, Long orderId,
                                                         int page, int size, String sort) {
        Pageable pageable = buildPageable(page, size, sort);
        Specification<Payment> spec = PaymentSpecifications.all();
        if (status != null) {
            spec = spec.and(PaymentSpecifications.hasStatus(status));
        }
        if (orderId != null) {
            spec = spec.and(PaymentSpecifications.hasOrder(orderId));
        }
        Page<Payment> result = paymentRepository.findAll(spec, pageable);
        return PageResponse.from(result, PaymentResponse::from);
    }

    /** Header wins over body; blank means "no key"; longer than 64 characters is rejected. */
    private String resolveIdempotencyKey(String headerKey, String bodyKey) {
        String key = (headerKey != null && !headerKey.isBlank()) ? headerKey : bodyKey;
        if (key == null || key.isBlank()) {
            return null;
        }
        key = key.trim();
        if (key.length() > 64) {
            throw new BadRequestException("Idempotency key must be at most 64 characters");
        }
        return key;
    }

    /** Validates paging input: page >= 0, size 1..100 (capped), sort field from a whitelist. */
    private Pageable buildPageable(int page, int size, String sort) {
        if (page < 0) {
            throw new BadRequestException("page must be 0 or greater");
        }
        if (size < 1) {
            throw new BadRequestException("size must be at least 1");
        }
        int cappedSize = Math.min(size, MAX_PAGE_SIZE);

        String field = "createdAt";
        Sort.Direction direction = Sort.Direction.DESC;
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(",");
            field = parts[0].trim();
            if (!SORT_FIELDS.contains(field)) {
                throw new BadRequestException("Unknown sort field '" + field + "'. Allowed: id, createdAt, amount, status");
            }
            if (parts.length > 1) {
                String dir = parts[1].trim();
                if ("asc".equalsIgnoreCase(dir)) {
                    direction = Sort.Direction.ASC;
                } else if ("desc".equalsIgnoreCase(dir)) {
                    direction = Sort.Direction.DESC;
                } else {
                    throw new BadRequestException("Sort direction must be asc or desc");
                }
            } else {
                direction = Sort.Direction.ASC;
            }
        }
        Sort ordering = Sort.by(direction, field);
        if (!"id".equals(field)) {
            ordering = ordering.and(Sort.by(Sort.Direction.DESC, "id"));
        }
        return PageRequest.of(page, cappedSize, ordering);
    }
}
