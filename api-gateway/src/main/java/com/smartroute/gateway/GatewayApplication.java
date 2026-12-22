package com.smartroute.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Entry point of the SmartRoute API gateway.
 *
 * <p>{@code @SpringBootApplication} turns on component scanning and auto-configuration
 * (Spring Cloud Gateway, WebFlux security, JPA, Eureka client...).
 * {@code @EnableScheduling} activates the {@code @Scheduled} jobs: the Eureka "last seen"
 * poller and the audit log retention cleanup.</p>
 */
@SpringBootApplication
@EnableScheduling
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
