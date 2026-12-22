package com.smartroute.order.repository;

import com.smartroute.order.entity.Order;
import com.smartroute.order.entity.OrderStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

/**
 * Data access for orders. Optional filters are handled with separate derived queries (chosen in
 * the service) instead of "param is null or ..." JPQL, which keeps the SQL simple and portable.
 */
public interface OrderRepository extends JpaRepository<Order, Long> {

    Page<Order> findByUserId(Long userId, Pageable pageable);

    Page<Order> findByUserIdAndStatus(Long userId, OrderStatus status, Pageable pageable);

    Page<Order> findByStatus(OrderStatus status, Pageable pageable);

    /**
     * Loads an order with SELECT ... FOR UPDATE so two concurrent status changes (for example a
     * cancel and a payment result) are serialised and the transition rules cannot be bypassed.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Order> findWithLockById(Long id);
}
