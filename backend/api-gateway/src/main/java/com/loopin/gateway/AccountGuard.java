package com.loopin.gateway;

import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.*;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;

@Component
class AccountGuard implements GlobalFilter, Ordered {
  private final WebClient auth;
  AccountGuard(@Value("${AUTH_SERVICE_URL:http://localhost:8081}") String url){
    auth=WebClient.create(url);
  }
  public int getOrder(){return -90;}
  public Mono<Void> filter(ServerWebExchange exchange,GatewayFilterChain chain){
    return exchange.getPrincipal().ofType(JwtAuthenticationToken.class).flatMap(token->
      auth.get().uri("/api/v1/auth/me").headers(h->h.setBearerAuth(token.getToken().getTokenValue()))
      .retrieve().bodyToMono(Map.class)
      .map(user->Objects.equals(user.get("roles").toString().replace(',',' '),token.getToken().getClaimAsString("scope")))
      .onErrorReturn(false)
    ).defaultIfEmpty(true).flatMap(ok->{
      if(ok)return chain.filter(exchange);
      exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
      return exchange.getResponse().setComplete();
    });
  }
}