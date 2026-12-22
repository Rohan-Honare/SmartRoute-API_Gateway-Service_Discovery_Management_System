package com.smartroute.payment.repository;

import com.smartroute.payment.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

/**
 * Data access for payments. Paged queries with optional filters are built with
 * {@link PaymentSpecifications} (Specification API), which avoids "(:param is null or ...)"
 * JPQL tricks and works the same on MySQL and H2.
 */
public interface PaymentRepository extends JpaRepository<Payment, Long>, JpaSpecificationExecutor<Payment> {

    Optional<Payment> findByUserIdAndIdempotencyKey(Long userId, String idempotencyKey);

    List<Payment> findByOrderIdOrderByCreatedAtDesc(Long orderId);
}
