package com.smartroute.gateway.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * A plain (NOT load balanced) WebClient. It is used to call the Eureka REST API and the
 * health URLs of service instances, which are real host:port addresses and not service ids.
 */
@Configuration
public class WebClientConfig {

    @Bean(name = "plainWebClient")
    public WebClient plainWebClient() {
        return WebClient.builder()
                .codecs(configurer -> configurer.defaultCodecs().maxInMemorySize(2 * 1024 * 1024))
                .build();
    }
}
