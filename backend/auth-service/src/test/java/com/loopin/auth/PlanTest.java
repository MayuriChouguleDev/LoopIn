package com.loopin.auth;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.web.server.ResponseStatusException;

class PlanTest {
  @Test void noLiveCheckout(){
    assertThrows(IllegalStateException.class,()->new PlanController(null,null,"rzp_live_example","example",true));
    var disabled=new PlanController(null,null,"","",false);
    assertEquals(503,assertThrows(ResponseStatusException.class,()->disabled.order(null)).getStatusCode().value());
  }
}