package com.smartroute.order.client;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartroute.order.config.ServedByFilter;
import com.smartroute.order.dto.ItemQuantity;
import com.smartroute.order.dto.ReserveRequest;
import com.smartroute.order.dto.ReserveResponse;
import com.smartroute.order.exception.ConflictException;
import com.smartroute.order.exception.ResourceNotFoundException;
import com.smartroute.order.exception.ServiceUnavailableException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * HTTP client for product-service internal API. The URL host "product-service" is a Eureka
 * service id: the @LoadBalanced builder resolves it to a live instance on every call. The internal
 * API key is sent in X-Internal-Key and is never logged.
 *
 * Error mapping: 404 -> ResourceNotFoundException, 409 -> ConflictException, any other error
 * status, I/O error or timeout -> ServiceUnavailableException.
 */
@Component
public class ProductClient {

    private static final Logger log = LoggerFactory.getLogger(ProductClient.class);

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public ProductClient(RestClient.Builder loadBalancedBuilder,
                         ObjectMapper objectMapper,
                         @Value("${app.internal.api-key}") String internalApiKey) {
        this.objectMapper = objectMapper;
        this.restClient = loadBalancedBuilder
                .baseUrl("http://product-service")
                .defaultHeader("X-Internal-Key", internalApiKey)
                .build();
    }

    /** Atomically takes stock for all items (all-or-nothing on the product side). */
    public ReserveResponse reserve(List<ItemQuantity> items) {
        try {
            ReserveResponse response = send("/internal/products/reserve", items).body(ReserveResponse.class);
            if (response == null || response.items() == null) {
                throw new ServiceUnavailableException("Product service returned an empty reservation");
            }
            return response;
        } catch (RestClientException | IllegalStateException ex) {
            log.error("Call to product-service failed (reserve): {}", ex.getMessage());
            throw new ServiceUnavailableException("Product service is currently unavailable");
        }
    }

    /** Gives stock back. Used by the compensating action and by cancellations. */
    public void release(List<ItemQuantity> items) {
        try {
            send("/internal/products/release", items).toBodilessEntity();
        } catch (RestClientException | IllegalStateException ex) {
            log.error("Call to product-service failed (release): {}", ex.getMessage());
            throw new ServiceUnavailableException("Product service is currently unavailable");
        }
    }

    private RestClient.ResponseSpec send(String path, List<ItemQuantity> items) {
        RestClient.RequestBodySpec spec = restClient.post()
                .uri(path)
                .contentType(MediaType.APPLICATION_JSON);
        String requestId = MDC.get(ServedByFilter.MDC_REQUEST_ID);
        if (requestId != null) {
            spec = spec.header("X-Request-Id", requestId);
        }
        return spec.body(new ReserveRequest(items))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (request, response) -> {
                    throw toException(response);
                });
    }

    private RuntimeException toException(ClientHttpResponse response) throws IOException {
        int status = response.getStatusCode().value();
        String message = readMessage(response);
        if (status == 404) {
            return new ResourceNotFoundException(message != null ? message : "Product not found");
        }
        if (status == 409) {
            return new ConflictException(message != null ? message : "Insufficient stock");
        }
        log.error("product-service answered with unexpected status {}", status);
        return new ServiceUnavailableException("Product service is currently unavailable");
    }

    /** Reads the "message" field of the product-service error body, or null if there is none. */
    private String readMessage(ClientHttpResponse response) {
        try (InputStream body = response.getBody()) {
            String json = new String(body.readAllBytes(), StandardCharsets.UTF_8);
            String text = objectMapper.readTree(json).path("message").asText(null);
            return (text == null || text.isBlank()) ? null : text;
        } catch (Exception ex) {
            return null;
        }
    }
}
