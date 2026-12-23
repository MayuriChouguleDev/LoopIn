package com.loopin.gateway;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import java.util.UUID;

@Component
public class CorrelationFilter implements GlobalFilter, Ordered {
  @Override public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
    String correlationId = exchange.getRequest().getHeaders().getFirst("X-Correlation-Id");
    if (correlationId == null || correlationId.isBlank()) correlationId = UUID.randomUUID().toString();
    ServerHttpRequest request = exchange.getRequest().mutate().headers(h -> h.remove("X-User-Id")).header("X-Correlation-Id", correlationId).build();
    exchange.getResponse().getHeaders().set("X-Correlation-Id", correlationId);
    return chain.filter(exchange.mutate().request(request).build());
  }
  @Override public int getOrder() { return -100; }
}
