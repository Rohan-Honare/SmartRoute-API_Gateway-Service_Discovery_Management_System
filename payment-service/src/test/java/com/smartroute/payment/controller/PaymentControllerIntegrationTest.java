package com.smartroute.payment.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;
import com.smartroute.payment.client.OrderClient;
import com.smartroute.payment.dto.InternalOrderResponse;
import com.smartroute.payment.entity.Payment;
import com.smartroute.payment.entity.PaymentMethod;
import com.smartroute.payment.entity.PaymentStatus;
import com.smartroute.payment.repository.PaymentRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;

import java.math.BigDecimal;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full-stack test of the web layer: real security filter chain, real validation, real JPA on an
 * in-memory H2 database (MySQL mode). Only OrderClient is mocked, so no other service is needed.
 * Users are simulated with Spring Security's jwt() post processor (subject = user id).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PaymentControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaymentRepository paymentRepository;

    @MockitoBean
    private OrderClient orderClient;

    @BeforeEach
    void setUp() {
        paymentRepository.deleteAll();
        when(orderClient.getOrder(10L))
                .thenReturn(new InternalOrderResponse(10L, 1L, "CREATED", new BigDecimal("250.00"), "INR"));
    }

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor user(long id) {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(jwt -> jwt.subject(String.valueOf(id)))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor admin() {
        return SecurityMockMvcRequestPostProcessors.jwt()
                .jwt(jwt -> jwt.subject("900"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_USER"));
    }

    private String body(Object orderId, String method) throws Exception {
        Map<String, Object> map = new java.util.LinkedHashMap<>();
        if (orderId != null) {
            map.put("orderId", orderId);
        }
        map.put("method", method);
        return objectMapper.writeValueAsString(map);
    }

    private Payment savePayment(long userId, long orderId, String key) {
        Payment p = new Payment();
        p.setOrderId(orderId);
        p.setUserId(userId);
        p.setAmount(new BigDecimal("100.00"));
        p.setCurrency("INR");
        p.setMethod(PaymentMethod.WALLET);
        p.setStatus(PaymentStatus.SUCCESS);
        p.setTransactionReference("SIM-test-" + userId + "-" + orderId);
        p.setIdempotencyKey(key);
        return paymentRepository.save(p);
    }

    @Test
    void createPaymentReturns201() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .with(user(1))
                        .header("Idempotency-Key", "abc-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(10, "UPI")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderId").value(10))
                .andExpect(jsonPath("$.userId").value(1))
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.transactionReference", startsWith("SIM-")))
                .andExpect(jsonPath("$.idempotencyKey").value("abc-1"));

        verify(orderClient).reportPaymentResult(anyLong(), any(PaymentStatus.class), anyLong());
    }

    @Test
    void repeatedRequestWithSameKeyReturns200AndSamePayment() throws Exception {
        MvcResult first = mockMvc.perform(post("/api/payments")
                        .with(user(1))
                        .header("Idempotency-Key", "same-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(10, "CARD")))
                .andExpect(status().isCreated())
                .andReturn();

        MvcResult second = mockMvc.perform(post("/api/payments")
                        .with(user(1))
                        .header("Idempotency-Key", "same-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(10, "CARD")))
                .andExpect(status().isOk())
                .andReturn();

        Integer firstId = JsonPath.read(first.getResponse().getContentAsString(), "$.id");
        Integer secondId = JsonPath.read(second.getResponse().getContentAsString(), "$.id");
        assertEquals(firstId, secondId);
        assertEquals(1, paymentRepository.count());
        verify(orderClient, times(1)).reportPaymentResult(anyLong(), any(PaymentStatus.class), anyLong());
    }

    @Test
    void missingOrderIdReturns400WithDetails() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .with(user(1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(null, "UPI")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/payments"))
                .andExpect(jsonPath("$.details.orderId").exists());
    }

    @Test
    void requestWithoutTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(10, "UPI")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void myPaymentsListsOnlyOwnPayments() throws Exception {
        savePayment(1, 10, "k1");
        savePayment(2, 11, "k2");

        mockMvc.perform(get("/api/payments/my").with(user(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].userId").value(1))
                .andExpect(jsonPath("$.first").value(true));
    }

    @Test
    void otherUsersPaymentIsForbiddenButAdminMayRead() throws Exception {
        Payment foreign = savePayment(2, 11, "k2");

        mockMvc.perform(get("/api/payments/" + foreign.getId()).with(user(1)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/payments/" + foreign.getId()).with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(2));
    }

    @Test
    void unknownPaymentReturns404() throws Exception {
        mockMvc.perform(get("/api/payments/987654").with(user(1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminListReturns200ButUserGets403() throws Exception {
        savePayment(1, 10, "k1");
        savePayment(2, 11, "k2");

        mockMvc.perform(get("/api/payments").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));

        mockMvc.perform(get("/api/payments").with(user(1)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void unknownSortFieldReturns400() throws Exception {
        mockMvc.perform(get("/api/payments").param("sort", "bogus,asc").with(admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void paymentsByOrderAreListedForOwner() throws Exception {
        savePayment(1, 10, "k1");
        savePayment(1, 12, "k3");

        mockMvc.perform(get("/api/payments/order/10").with(user(1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].orderId").value(10));

        mockMvc.perform(get("/api/payments/order/10").with(user(2)))
                .andExpect(status().isForbidden());
    }
}
