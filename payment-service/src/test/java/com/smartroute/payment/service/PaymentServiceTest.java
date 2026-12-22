package com.smartroute.payment.service;

import com.smartroute.payment.client.OrderClient;
import com.smartroute.payment.dto.InternalOrderResponse;
import com.smartroute.payment.dto.PaymentRequest;
import com.smartroute.payment.dto.SimulatedOutcome;
import com.smartroute.payment.entity.Payment;
import com.smartroute.payment.entity.PaymentMethod;
import com.smartroute.payment.entity.PaymentStatus;
import com.smartroute.payment.exception.BadRequestException;
import com.smartroute.payment.exception.ConflictException;
import com.smartroute.payment.exception.ForbiddenException;
import com.smartroute.payment.exception.ResourceNotFoundException;
import com.smartroute.payment.exception.ServiceUnavailableException;
import com.smartroute.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests of PaymentService with mocked collaborators (no Spring context, no database,
 * no HTTP). The transaction manager is mocked so we can verify commit versus rollback.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PaymentServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long ORDER_ID = 5L;

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private OrderClient orderClient;

    @Mock
    private PlatformTransactionManager transactionManager;

    private TransactionStatus transactionStatus;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        transactionStatus = new SimpleTransactionStatus();
        when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);
        when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            Payment p = invocation.getArgument(0);
            ReflectionTestUtils.setField(p, "id", 100L);
            return p;
        });
        service = new PaymentService(paymentRepository, orderClient, transactionManager);
    }

    private InternalOrderResponse order(Long ownerId, String status) {
        return new InternalOrderResponse(ORDER_ID, ownerId, status, new BigDecimal("499.00"), "INR");
    }

    private PaymentRequest request(SimulatedOutcome outcome, String key) {
        return new PaymentRequest(ORDER_ID, PaymentMethod.UPI, outcome, key);
    }

    private Payment storedPayment(String key) {
        Payment p = new Payment();
        ReflectionTestUtils.setField(p, "id", 77L);
        p.setOrderId(ORDER_ID);
        p.setUserId(USER_ID);
        p.setAmount(new BigDecimal("499.00"));
        p.setCurrency("INR");
        p.setMethod(PaymentMethod.UPI);
        p.setStatus(PaymentStatus.SUCCESS);
        p.setTransactionReference("SIM-stored");
        p.setIdempotencyKey(key);
        return p;
    }

    @Test
    void successfulPaymentIsSavedAndOrderIsNotified() {
        when(orderClient.getOrder(ORDER_ID)).thenReturn(order(USER_ID, "CREATED"));

        PaymentService.CreatePaymentResult result = service.createPayment(USER_ID, request(null, null), null);

        assertTrue(result.created());
        assertEquals(PaymentStatus.SUCCESS, result.payment().status());
        assertEquals(new BigDecimal("499.00"), result.payment().amount());
        assertNotNull(result.payment().transactionReference());
        assertTrue(result.payment().transactionReference().startsWith("SIM-"));
        assertNull(result.payment().failureReason());
        verify(orderClient).reportPaymentResult(ORDER_ID, PaymentStatus.SUCCESS, 100L);
        verify(transactionManager).commit(transactionStatus);
    }

    @Test
    void simulatedFailureIsSavedAsFailedWithReason() {
        when(orderClient.getOrder(ORDER_ID)).thenReturn(order(USER_ID, "PAYMENT_FAILED"));

        PaymentService.CreatePaymentResult result =
                service.createPayment(USER_ID, request(SimulatedOutcome.FAILURE, null), null);

        assertTrue(result.created());
        assertEquals(PaymentStatus.FAILED, result.payment().status());
        assertEquals("Simulated payment failure", result.payment().failureReason());
        verify(orderClient).reportPaymentResult(ORDER_ID, PaymentStatus.FAILED, 100L);
    }

    @Test
    void sameIdempotencyKeyReturnsStoredPaymentWithoutNewCharge() {
        when(paymentRepository.findByUserIdAndIdempotencyKey(USER_ID, "key-1"))
                .thenReturn(Optional.of(storedPayment("key-1")));

        PaymentService.CreatePaymentResult result =
                service.createPayment(USER_ID, request(null, null), "key-1");

        assertFalse(result.created());
        assertEquals(77L, result.payment().id());
        verify(orderClient, never()).getOrder(anyLong());
        verify(paymentRepository, never()).saveAndFlush(any(Payment.class));
        verify(orderClient, never()).reportPaymentResult(anyLong(), any(), anyLong());
    }

    @Test
    void idempotencyKeyReusedForAnotherOrderIsConflict() {
        when(paymentRepository.findByUserIdAndIdempotencyKey(USER_ID, "key-1"))
                .thenReturn(Optional.of(storedPayment("key-1")));
        PaymentRequest other = new PaymentRequest(999L, PaymentMethod.CARD, null, "key-1");

        assertThrows(ConflictException.class, () -> service.createPayment(USER_ID, other, null));
    }

    @Test
    void uniqueKeyRaceReturnsTheWinnersPayment() {
        when(orderClient.getOrder(ORDER_ID)).thenReturn(order(USER_ID, "CREATED"));
        when(paymentRepository.findByUserIdAndIdempotencyKey(USER_ID, "race"))
                .thenReturn(Optional.empty(), Optional.of(storedPayment("race")));
        when(paymentRepository.saveAndFlush(any(Payment.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));

        PaymentService.CreatePaymentResult result =
                service.createPayment(USER_ID, request(null, null), "race");

        assertFalse(result.created());
        assertEquals(77L, result.payment().id());
        verify(transactionManager).rollback(transactionStatus);
    }

    @Test
    void payingSomeoneElsesOrderIsForbidden() {
        when(orderClient.getOrder(ORDER_ID)).thenReturn(order(2L, "CREATED"));

        assertThrows(ForbiddenException.class,
                () -> service.createPayment(USER_ID, request(null, null), null));
        verify(paymentRepository, never()).saveAndFlush(any(Payment.class));
    }

    @Test
    void unknownOrderIsNotFound() {
        when(orderClient.getOrder(ORDER_ID)).thenThrow(new ResourceNotFoundException("Order 5 not found"));

        assertThrows(ResourceNotFoundException.class,
                () -> service.createPayment(USER_ID, request(null, null), null));
        verify(paymentRepository, never()).saveAndFlush(any(Payment.class));
    }

    @Test
    void orderThatIsNotPayableIsConflict() {
        when(orderClient.getOrder(ORDER_ID)).thenReturn(order(USER_ID, "PAID"));

        assertThrows(ConflictException.class,
                () -> service.createPayment(USER_ID, request(null, null), null));
        verify(paymentRepository, never()).saveAndFlush(any(Payment.class));
    }

    @Test
    void orderServiceDownWhileNotifyingRollsBackThePayment() {
        when(orderClient.getOrder(ORDER_ID)).thenReturn(order(USER_ID, "CREATED"));
        doThrow(new ServiceUnavailableException("Order service is unavailable"))
                .when(orderClient).reportPaymentResult(anyLong(), any(PaymentStatus.class), anyLong());

        assertThrows(ServiceUnavailableException.class,
                () -> service.createPayment(USER_ID, request(null, null), null));

        verify(paymentRepository).saveAndFlush(any(Payment.class));
        verify(transactionManager).rollback(transactionStatus);
        verify(transactionManager, never()).commit(any(TransactionStatus.class));
    }

    @Test
    void unknownSortFieldIsRejected() {
        assertThrows(BadRequestException.class,
                () -> service.listAllPayments(null, null, 0, 20, "password,asc"));
    }
}
