package com.smartroute.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.security.Principal;

/**
 * Runs after Spring Security (gateway filters always run after web filters) and copies the
 * authenticated user's name (the JWT subject = user id) into an exchange attribute, so the request
 * logging filter can store it. Anonymous requests simply leave the attribute unset.
 */
@Component
public class UserContextGlobalFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.<Principal>getPrincipal()
                .map(Principal::getName)
                .doOnNext(name -> exchange.getAttributes().put(GatewayAttributes.USER_ID_ATTR, name))
                .then(Mono.defer(() -> chain.filter(exchange)));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }
}
