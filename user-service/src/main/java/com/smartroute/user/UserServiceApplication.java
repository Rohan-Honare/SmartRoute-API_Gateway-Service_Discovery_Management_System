package com.smartroute.user;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the user-service.
 *
 * <p>{@code @SpringBootApplication} turns on component scanning for this package and its
 * sub-packages, auto-configuration (web, JPA, security, Eureka client ...) and configuration
 * classes. The Eureka client registers the service as {@code user-service} automatically because
 * the Eureka starter is on the classpath.
 */
@SpringBootApplication
public class UserServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UserServiceApplication.class, args);
    }
}
