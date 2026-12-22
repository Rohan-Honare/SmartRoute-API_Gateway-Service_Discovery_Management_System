package com.smartroute.order.config;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * The single RestClient.Builder of this service. @LoadBalanced makes Spring Cloud LoadBalancer
 * replace the host in a URL such as http://product-service with a real instance from Eureka, and
 * it rotates between instances (round robin). Timeouts stop a slow product-service from blocking
 * order requests: 2 s to connect, 5 s to read.
 */
@Configuration
public class RestClientConfig {

    @Bean
    @LoadBalanced
    public RestClient.Builder loadBalancedRestClientBuilder() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(2000);
        requestFactory.setReadTimeout(5000);
        return RestClient.builder().requestFactory(requestFactory);
    }
}
