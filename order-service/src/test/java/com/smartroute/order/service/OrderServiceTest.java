package com.smartroute.order.service;

import com.smartroute.order.client.ProductClient;
import com.smartroute.order.dto.ItemQuantity;
import com.smartroute.order.dto.OrderCreateRequest;
import com.smartroute.order.dto.OrderItemRequest;
import com.smartroute.order.dto.OrderResponse;
import com.smartroute.order.dto.ReserveResponse;
import com.smartroute.order.dto.ReservedItem;
import com.smartroute.order.entity.Order;
import com.smartroute.order.entity.OrderItem;
import com.smartroute.order.entity.OrderStatus;
import com.smartroute.order.exception.BadRequestException;
import com.smartroute.order.exception.ConflictException;
import com.smartroute.order.exception.ForbiddenException;
import com.smartroute.order.exception.ServiceUnavailableException;
import com.smartroute.order.repository.OrderRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests of OrderService with mocked repository, product client and transaction manager. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OrderServiceTest {

    @Mock
    private OrderRepository orderRepository;
    @Mock
    private ProductClient productClient;
    @Mock
    private PlatformTransactionManager transactionManager;

    private OrderService orderService;

    @BeforeEach
    void setUp() {
        orderService = new OrderService(orderRepository, productClient, transactionManager);
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void reserveAnswersWith(String price) {
        when(productClient.reserve(anyList())).thenAnswer(invocation -> {
            List<ItemQuantity> requested = invocation.getArgument(0);
            List<ReservedItem> items = requested.stream()
                    .map(i -> new ReservedItem(i.productId(), "Product " + i.productId(), new BigDecimal(price),
                            i.quantity()))
                    .toList();
            return new ReserveResponse(items);
        });
    }

    private static OrderCreateRequest request(OrderItemRequest... items) {
        return new OrderCreateRequest(List.of(items), "12 MG Road, Pune");
    }

    private static Order orderWithStatus(Long userId, OrderStatus status) {
        Order order = new Order();
        order.setUserId(userId);
        order.setStatus(status);
        order.setCurrency("INR");
        order.setShippingAddress("12 MG Road, Pune");
        order.setTotalAmount(new BigDecimal("30.00"));
        OrderItem item = new OrderItem();
        item.setProductId(7L);
        item.setProductName("Pen");
        item.setUnitPrice(new BigDecimal("10.00"));
        item.setQuantity(3);
        item.setLineTotal(new BigDecimal("30.00"));
        order.addItem(item);
        return order;
    }

    @Test
    void createCalculatesTotalAndSnapshotsPrices() {
        when(productClient.reserve(anyList())).thenReturn(new ReserveResponse(List.of(
                new ReservedItem(1L, "Laptop", new BigDecimal("999.50"), 2),
                new ReservedItem(2L, "Mouse", new BigDecimal("10.25"), 1))));

        OrderResponse response = orderService.create(3L, "a@b.com",
                request(new OrderItemRequest(1L, 2), new OrderItemRequest(2L, 1)));

        assertEquals(OrderStatus.CREATED, response.status());
        assertEquals(new BigDecimal("2009.25"), response.totalAmount());
        assertEquals("INR", response.currency());
        assertEquals(3L, response.userId());
        assertEquals(2, response.items().size());
        assertEquals("Laptop", response.items().get(0).productName());
        assertEquals(new BigDecimal("999.50"), response.items().get(0).unitPrice());
        assertEquals(new BigDecimal("1999.00"), response.items().get(0).lineTotal());
    }

    @Test
    void createMergesDuplicateProducts() {
        reserveAnswersWith("10.00");

        OrderResponse response = orderService.create(3L, "a@b.com", request(
                new OrderItemRequest(1L, 2), new OrderItemRequest(1L, 3), new OrderItemRequest(2L, 1)));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ItemQuantity>> captor = ArgumentCaptor.forClass(List.class);
        verify(productClient).reserve(captor.capture());
        assertEquals(List.of(new ItemQuantity(1L, 5), new ItemQuantity(2L, 1)), captor.getValue());
        assertEquals(2, response.items().size());
        assertEquals(new BigDecimal("60.00"), response.totalAmount());
    }

    @Test
    void insufficientStockPropagatesAndNothingIsSaved() {
        when(productClient.reserve(anyList())).thenThrow(new ConflictException("Insufficient stock for product 1"));

        assertThrows(ConflictException.class,
                () -> orderService.create(3L, "a@b.com", request(new OrderItemRequest(1L, 2))));

        verify(orderRepository, never()).save(any(Order.class));
        verify(productClient, never()).release(anyList());
    }

    @Test
    void releaseIsCalledWhenPersistenceFails() {
        reserveAnswersWith("10.00");
        when(orderRepository.save(any(Order.class))).thenThrow(new DataIntegrityViolationException("db down"));

        assertThrows(DataIntegrityViolationException.class,
                () -> orderService.create(3L, "a@b.com", request(new OrderItemRequest(1L, 2))));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ItemQuantity>> captor = ArgumentCaptor.forClass(List.class);
        verify(productClient).release(captor.capture());
        assertEquals(List.of(new ItemQuantity(1L, 2)), captor.getValue());
    }

    @Test
    void failedCompensationDoesNotHideTheOriginalError() {
        reserveAnswersWith("10.00");
        when(orderRepository.save(any(Order.class))).thenThrow(new DataIntegrityViolationException("db down"));
        doThrow(new ServiceUnavailableException("down")).when(productClient).release(anyList());

        assertThrows(DataIntegrityViolationException.class,
                () -> orderService.create(3L, "a@b.com", request(new OrderItemRequest(1L, 2))));
    }

    @Test
    void cancelChangesStatusAndReleasesStock() {
        Order order = orderWithStatus(3L, OrderStatus.CREATED);
        when(orderRepository.findWithLockById(10L)).thenReturn(Optional.of(order));

        OrderResponse response = orderService.cancel(10L, 3L, false);

        assertEquals(OrderStatus.CANCELLED, response.status());
        verify(productClient).release(List.of(new ItemQuantity(7L, 3)));
    }

    @Test
    void cancelByAnotherUserIsForbiddenButAdminMay() {
        Order order = orderWithStatus(3L, OrderStatus.CREATED);
        when(orderRepository.findWithLockById(10L)).thenReturn(Optional.of(order));

        assertThrows(ForbiddenException.class, () -> orderService.cancel(10L, 4L, false));
        verify(productClient, never()).release(anyList());

        OrderResponse response = orderService.cancel(10L, 99L, true);
        assertEquals(OrderStatus.CANCELLED, response.status());
    }

    @Test
    void cancelOfPaidOrderIsConflict() {
        Order order = orderWithStatus(3L, OrderStatus.PAID);
        when(orderRepository.findWithLockById(10L)).thenReturn(Optional.of(order));

        assertThrows(ConflictException.class, () -> orderService.cancel(10L, 3L, false));
        verify(productClient, never()).release(anyList());
        assertEquals(OrderStatus.PAID, order.getStatus());
    }

    @Test
    void adminStatusUpdateFollowsTransitionTable() {
        Order created = orderWithStatus(3L, OrderStatus.CREATED);
        when(orderRepository.findWithLockById(11L)).thenReturn(Optional.of(created));
        assertThrows(ConflictException.class, () -> orderService.updateStatus(11L, OrderStatus.SHIPPED));

        Order paid = orderWithStatus(3L, OrderStatus.PAID);
        when(orderRepository.findWithLockById(12L)).thenReturn(Optional.of(paid));
        assertEquals(OrderStatus.SHIPPED, orderService.updateStatus(12L, OrderStatus.SHIPPED).status());
    }

    @Test
    void adminStatusUpdateRejectsStatusesOutsideTheAllowedSet() {
        assertThrows(BadRequestException.class, () -> orderService.updateStatus(1L, OrderStatus.PAID));
    }

    @Test
    void sortFieldWhitelistAndSizeCap() {
        assertThrows(BadRequestException.class,
                () -> orderService.listAll(null, null, 0, 20, "password,asc"));
        assertEquals(100, PageableFactory.of(0, 500, null, OrderService.ADMIN_SORT_FIELDS,
                org.springframework.data.domain.Sort.unsorted()).getPageSize());
    }
}
