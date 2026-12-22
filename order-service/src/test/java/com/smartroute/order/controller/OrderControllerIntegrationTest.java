package com.smartroute.order.controller;

import com.smartroute.order.client.ProductClient;
import com.smartroute.order.dto.ReserveResponse;
import com.smartroute.order.dto.ReservedItem;
import com.smartroute.order.entity.Order;
import com.smartroute.order.entity.OrderItem;
import com.smartroute.order.entity.OrderStatus;
import com.smartroute.order.exception.ConflictException;
import com.smartroute.order.exception.ServiceUnavailableException;
import com.smartroute.order.repository.OrderRepository;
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
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.math.BigDecimal;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end tests through the full security chain, with H2 and a mocked product-service client. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderControllerIntegrationTest {

    private static final String INTERNAL_KEY = "test-internal-key";
    private static final String VALID_BODY = """
            {"items":[{"productId":1,"quantity":2}],"shippingAddress":"12 MG Road, Pune"}
            """;

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private OrderRepository orderRepository;

    @MockitoBean
    private ProductClient productClient;

    @BeforeEach
    void clean() {
        orderRepository.deleteAll();
    }

    private static RequestPostProcessor user(String id) {
        return jwt().jwt(token -> token.subject(id).claim("email", "user" + id + "@x.com"))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    private static RequestPostProcessor admin() {
        return jwt().jwt(token -> token.subject("1").claim("email", "admin@x.com"))
                .authorities(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_USER"));
    }

    private Order saveOrder(Long userId, OrderStatus status) {
        Order order = new Order();
        order.setUserId(userId);
        order.setUserEmail("user" + userId + "@x.com");
        order.setStatus(status);
        order.setCurrency("INR");
        order.setShippingAddress("12 MG Road, Pune");
        order.setTotalAmount(new BigDecimal("100.00"));
        OrderItem item = new OrderItem();
        item.setProductId(1L);
        item.setProductName("Pen");
        item.setUnitPrice(new BigDecimal("50.00"));
        item.setQuantity(2);
        item.setLineTotal(new BigDecimal("100.00"));
        order.addItem(item);
        return orderRepository.save(order);
    }

    @Test
    void createReturns201WithPriceSnapshot() throws Exception {
        when(productClient.reserve(anyList())).thenReturn(new ReserveResponse(List.of(
                new ReservedItem(1L, "Laptop", new BigDecimal("999.50"), 2))));

        mockMvc.perform(post("/api/orders").with(user("3")).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.userId").value(3))
                .andExpect(jsonPath("$.userEmail").value("user3@x.com"))
                .andExpect(jsonPath("$.totalAmount").value(1999.00))
                .andExpect(jsonPath("$.items", hasSize(1)))
                .andExpect(jsonPath("$.items[0].productName").value("Laptop"));
        assertEquals(1, orderRepository.count());
    }

    @Test
    void createWithInvalidBodyReturns400() throws Exception {
        mockMvc.perform(post("/api/orders").with(user("3")).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[],\"shippingAddress\":\"x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/orders"))
                .andExpect(jsonPath("$.details.shippingAddress").exists());
    }

    @Test
    void createWithoutTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void insufficientStockReturns409AndProductUnavailableReturns503() throws Exception {
        when(productClient.reserve(anyList())).thenThrow(new ConflictException("Insufficient stock for product 1"));
        mockMvc.perform(post("/api/orders").with(user("3")).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Insufficient stock for product 1"));

        // doThrow().when() is needed because calling reserve() inside when() would throw the first stub.
        doThrow(new ServiceUnavailableException("Product service is currently unavailable"))
                .when(productClient).reserve(anyList());
        mockMvc.perform(post("/api/orders").with(user("3")).contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void myOrdersReturnsOnlyOwnOrders() throws Exception {
        saveOrder(3L, OrderStatus.CREATED);
        saveOrder(4L, OrderStatus.CREATED);

        mockMvc.perform(get("/api/orders/my").with(user("3")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].userId").value(3))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.first").value(true));
    }

    @Test
    void otherUsersOrderIsForbiddenButOwnerAndAdminCanRead() throws Exception {
        Order order = saveOrder(3L, OrderStatus.CREATED);

        mockMvc.perform(get("/api/orders/" + order.getId()).with(user("4")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/orders/" + order.getId()).with(user("3")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(1)));
        mockMvc.perform(get("/api/orders/" + order.getId()).with(admin()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/orders/999999").with(admin()))
                .andExpect(status().isNotFound());
    }

    @Test
    void adminListIsAllowedForAdminAndForbiddenForUser() throws Exception {
        saveOrder(3L, OrderStatus.CREATED);
        saveOrder(4L, OrderStatus.PAID);

        mockMvc.perform(get("/api/orders").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)));
        mockMvc.perform(get("/api/orders").param("status", "PAID").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));
        mockMvc.perform(get("/api/orders").with(user("3")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Access denied"));
    }

    @Test
    void unknownSortFieldReturns400() throws Exception {
        mockMvc.perform(get("/api/orders").param("sort", "userEmail,asc").with(admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelReleasesStockAndSecondCancelConflicts() throws Exception {
        Order order = saveOrder(3L, OrderStatus.CREATED);

        mockMvc.perform(put("/api/orders/" + order.getId() + "/cancel").with(user("3")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        verify(productClient).release(anyList());

        mockMvc.perform(put("/api/orders/" + order.getId() + "/cancel").with(user("3")))
                .andExpect(status().isConflict());
    }

    @Test
    void cancelOfAnotherUsersOrderIsForbidden() throws Exception {
        Order order = saveOrder(3L, OrderStatus.CREATED);
        mockMvc.perform(put("/api/orders/" + order.getId() + "/cancel").with(user("4")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminStatusUpdateRules() throws Exception {
        Order paid = saveOrder(3L, OrderStatus.PAID);
        Order created = saveOrder(3L, OrderStatus.CREATED);

        mockMvc.perform(put("/api/orders/" + paid.getId() + "/status").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SHIPPED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SHIPPED"));
        mockMvc.perform(put("/api/orders/" + created.getId() + "/status").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SHIPPED\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(put("/api/orders/" + created.getId() + "/status").with(admin())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAID\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/orders/" + created.getId() + "/status").with(user("3"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void internalGetRequiresTheInternalKey() throws Exception {
        Order order = saveOrder(3L, OrderStatus.CREATED);

        mockMvc.perform(get("/internal/orders/" + order.getId()).header("X-Internal-Key", INTERNAL_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(order.getId()))
                .andExpect(jsonPath("$.userId").value(3))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.currency").value("INR"));
        mockMvc.perform(get("/internal/orders/" + order.getId()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/internal/orders/" + order.getId()).header("X-Internal-Key", "wrong"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/internal/orders/999999").header("X-Internal-Key", INTERNAL_KEY))
                .andExpect(status().isNotFound());
    }

    @Test
    void paymentResultTransitions() throws Exception {
        Order order = saveOrder(3L, OrderStatus.CREATED);
        String url = "/internal/orders/" + order.getId() + "/payment-result";

        mockMvc.perform(put(url).header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAYMENT_FAILED\",\"paymentId\":5}"))
                .andExpect(status().isNoContent());
        assertEquals(OrderStatus.PAYMENT_FAILED, orderRepository.findById(order.getId()).orElseThrow().getStatus());

        mockMvc.perform(put(url).header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAID\",\"paymentId\":6}"))
                .andExpect(status().isNoContent());
        Order paid = orderRepository.findById(order.getId()).orElseThrow();
        assertEquals(OrderStatus.PAID, paid.getStatus());
        assertEquals(6L, paid.getPaymentId());

        // PAID -> PAID is not allowed
        mockMvc.perform(put(url).header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAID\",\"paymentId\":7}"))
                .andExpect(status().isConflict());
    }

    @Test
    void paymentResultValidationAndKey() throws Exception {
        Order order = saveOrder(3L, OrderStatus.CREATED);
        String url = "/internal/orders/" + order.getId() + "/payment-result";

        mockMvc.perform(put(url).header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"SHIPPED\",\"paymentId\":5}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(url).header("X-Internal-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"PAID\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(url).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"PAID\",\"paymentId\":5}"))
                .andExpect(status().isUnauthorized());
    }
}
