package com.smartroute.payment.client;

import com.smartroute.payment.config.ServedByFilter;
import com.smartroute.payment.dto.InternalOrderResponse;
import com.smartroute.payment.dto.PaymentResultRequest;
import com.smartroute.payment.entity.PaymentStatus;
import com.smartroute.payment.exception.ConflictException;
import com.smartroute.payment.exception.ResourceNotFoundException;
import com.smartroute.payment.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * HTTP client for order-service's internal API (contract section 10). The host name
 * "order-service" is a Eureka service id, not a DNS name: the load-balanced builder resolves it.
 * The shared internal API key proves the caller is another SmartRoute service. The key and the
 * caller's token are never logged.
 *
 * Error mapping: 404 becomes ResourceNotFoundException, 409 ConflictException, and 5xx, I/O errors,
 * timeouts or "no instances available" become ServiceUnavailableException.
 */
@Component
public class OrderClient {

    private static final Logger log = LoggerFactory.getLogger(OrderClient.class);

    private static final String BASE_URL = "http://order-service";
    private static final String INTERNAL_KEY_HEADER = "X-Internal-Key";
    private static final String REQUEST_ID_HEADER = "X-Request-Id";

    private final RestClient restClient;

    public OrderClient(@LoadBalanced RestClient.Builder loadBalancedBuilder,
                       @Value("${app.internal.api-key}") String internalApiKey) {
        this.restClient = loadBalancedBuilder
                .baseUrl(BASE_URL)
                .defaultHeader(INTERNAL_KEY_HEADER, internalApiKey)
                .build();
    }

    /** Reads the order (owner, status, amount) needed to decide whether it can be paid. */
    public InternalOrderResponse getOrder(Long orderId) {
        try {
            InternalOrderResponse order = restClient.get()
                    .uri("/internal/orders/{id}", orderId)
                    .headers(this::addRequestId)
                    .retrieve()
                    .body(InternalOrderResponse.class);
            if (order == null) {
                throw new ServiceUnavailableException("Order service returned an empty response");
            }
            return order;
        } catch (RestClientResponseException ex) {
            throw translate(ex, orderId, "read order");
        } catch (RestClientException | IllegalStateException ex) {
            log.warn("Order service call failed (read order {}): {}", orderId, ex.getClass().getSimpleName());
            throw new ServiceUnavailableException("Order service is unavailable. Please try again later.", ex);
        }
    }

    /** Tells order-service the outcome so it can move the order to PAID or PAYMENT_FAILED. */
    public void reportPaymentResult(Long orderId, PaymentStatus paymentStatus, Long paymentId) {
        String orderStatus = paymentStatus == PaymentStatus.SUCCESS ? "PAID" : "PAYMENT_FAILED";
        try {
            restClient.put()
                    .uri("/internal/orders/{id}/payment-result", orderId)
                    .headers(this::addRequestId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new PaymentResultRequest(orderStatus, paymentId))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw translate(ex, orderId, "update order");
        } catch (RestClientException | IllegalStateException ex) {
            log.warn("Order service call failed (update order {}): {}", orderId, ex.getClass().getSimpleName());
            throw new ServiceUnavailableException("Order service is unavailable. Please try again later.", ex);
        }
    }

    private RuntimeException translate(RestClientResponseException ex, Long orderId, String action) {
        int status = ex.getStatusCode().value();
        if (status == 404) {
            return new ResourceNotFoundException("Order " + orderId + " not found");
        }
        if (status == 409) {
            return new ConflictException("Order " + orderId + " cannot accept this payment result in its current state");
        }
        // 5xx, or an unexpected 4xx such as 401 (wrong internal key = configuration problem).
        log.error("Order service answered HTTP {} while trying to {} {}", status, action, orderId);
        return new ServiceUnavailableException("Order service is unavailable. Please try again later.", ex);
    }

    private void addRequestId(HttpHeaders headers) {
        String requestId = MDC.get(ServedByFilter.REQUEST_ID_MDC_KEY);
        if (requestId != null) {
            headers.set(REQUEST_ID_HEADER, requestId);
        }
    }
}
