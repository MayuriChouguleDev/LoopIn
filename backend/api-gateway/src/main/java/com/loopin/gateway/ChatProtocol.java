package com.loopin.gateway;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.server.*;
import reactor.core.publisher.Mono;

// Browser sockets cannot set Authorization. Remove the credential before subprotocol negotiation.
@Component @Order(-200)
class ChatProtocol implements WebFilter {
  public Mono<Void> filter(ServerWebExchange exchange,WebFilterChain chain){
    var req=exchange.getRequest();
    String protocol=req.getHeaders().getFirst("Sec-WebSocket-Protocol");
    if(req.getPath().value().startsWith("/api/v1/requests/chat/") &&
       "websocket".equalsIgnoreCase(req.getHeaders().getUpgrade()) && protocol!=null){
      String[] parts=protocol.split(", *");
      if(parts.length==2 && "loopin".equals(parts[0])){
        var authenticated=req.mutate().headers(h->{
          h.setBearerAuth(parts[1]); h.set("Sec-WebSocket-Protocol","loopin");
        }).build();
        return chain.filter(exchange.mutate().request(authenticated).build());
      }
    }
    return chain.filter(exchange);
  }
}