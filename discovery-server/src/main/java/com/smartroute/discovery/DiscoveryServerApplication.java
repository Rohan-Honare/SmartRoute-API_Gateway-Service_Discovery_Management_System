package com.smartroute.discovery;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;

/**
 * Entry point of the SmartRoute service registry.
 *
 * <p>{@code @EnableEurekaServer} turns this Spring Boot application into a Netflix Eureka server.
 * Every other SmartRoute application registers itself here (service registration), sends a
 * heartbeat every few seconds (lease renewal) and asks this server where other services run
 * (service discovery). The Eureka dashboard is served at {@code http://localhost:8761}.</p>
 */
@SpringBootApplication
@EnableEurekaServer
public class DiscoveryServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(DiscoveryServerApplication.class, args);
    }
}
