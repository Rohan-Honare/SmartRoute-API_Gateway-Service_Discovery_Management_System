package com.smartroute.product;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the product-service. @SpringBootApplication turns on component scanning for
 * com.smartroute.product.*, auto-configuration and configuration classes. The Eureka client
 * dependency registers this service as "product-service" with the discovery server automatically.
 */
@SpringBootApplication
public class ProductServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProductServiceApplication.class, args);
    }
}
