package com.smartroute.gateway.config;

import com.smartroute.gateway.util.ClientIpResolver;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.publisher.Mono;

/**
 * Rate limiting needs to know "who" is calling. The {@code RequestRateLimiter} filter in
 * application.yml refers to this bean with {@code key-resolver: "#{@ipKeyResolver}"}, so each
 * client IP gets its own token bucket stored in Redis.
 */
@Configuration
public class RateLimiterConfig {

    @Bean(name = "ipKeyResolver")
    public KeyResolver ipKeyResolver() {
        return exchange -> Mono.just(ClientIpResolver.resolve(exchange.getRequest()));
    }
}
