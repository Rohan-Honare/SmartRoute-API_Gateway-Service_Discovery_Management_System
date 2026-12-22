package com.smartroute.gateway.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.reactive.server.WebTestClient;

class FallbackControllerTest {

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToController(new FallbackController()).build();
    }

    @Test
    void getReturns503WithServiceMessage() {
        client.get().uri("/fallback/product-service")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.status").isEqualTo(503)
                .jsonPath("$.error").isEqualTo("Service Unavailable")
                .jsonPath("$.message")
                .isEqualTo("product-service is temporarily unavailable. Please try again later.")
                .jsonPath("$.path").isEqualTo("/fallback/product-service");
    }

    @Test
    void postAndDeleteAreHandledToo() {
        client.post().uri("/fallback/order-service")
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectBody()
                .jsonPath("$.message")
                .isEqualTo("order-service is temporarily unavailable. Please try again later.");

        client.delete().uri("/fallback/payment-service")
                .exchange()
                .expectStatus().isEqualTo(503);
    }
}
