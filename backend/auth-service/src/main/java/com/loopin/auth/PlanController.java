package com.loopin.auth;

import java.util.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController @RequestMapping("/api/v1/auth/plan")
class PlanController {
  private final JdbcTemplate db;
  private final String key,secret;
  private final RestClient provider;
  private static final int PRICE=9900;

  PlanController(JdbcTemplate db,RestClient.Builder builder,
      @Value("${RAZORPAY_KEY_ID:}") String key,@Value("${RAZORPAY_KEY_SECRET:}") String secret,
      @Value("${RAZORPAY_ENABLED:false}") boolean enabled){
    this.db=db;this.key=key;this.secret=secret;
    if(enabled && (!key.matches("rzp_test_[A-Za-z0-9]+") || secret.isBlank()))
      throw new IllegalStateException("Only Razorpay TEST credentials are accepted");
    provider=enabled?builder.baseUrl("https://api.razorpay.com/v1")
      .defaultHeaders(h->h.setBasicAuth(key,secret)).build():null;
  }
  private UUID id(Jwt user){return UUID.fromString(user.getSubject());}

  @GetMapping
  Map<String,Object> status(@AuthenticationPrincipal Jwt user){
    var rows=db.queryForList("select source,expires_at as expires from core.demo_plans where user_id=? and expires_at>now()",id(user));
    return Map.of("testCheckout",provider!=null,"active",!rows.isEmpty(),"plan",rows.isEmpty()?Map.of():rows.getFirst());
  }
  private void activate(UUID uid,String source){
    db.update("""
      insert into core.demo_plans values(?,?,now()+interval '30 days')
      on conflict(user_id) do update set source=excluded.source,expires_at=excluded.expires_at
      """,uid,source);
  }
  @PostMapping("/demo")
  Map<String,Object> demo(@AuthenticationPrincipal Jwt user){
    activate(id(user),"Free local demo");return status(user);
  }
  @PostMapping("/cancel")
  Map<String,Object> cancel(@AuthenticationPrincipal Jwt user){
    db.update("delete from core.demo_plans where user_id=?",id(user));return status(user);
  }
  private void requireTest(){
    if(provider==null)throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Test checkout is disabled");
  }
  @PostMapping("/order")
  Map<String,Object> order(@AuthenticationPrincipal Jwt user){
    requireTest();
    JsonNode response=provider.post().uri("/orders").contentType(MediaType.APPLICATION_JSON)
      .body(Map.of("amount",PRICE,"currency","INR","receipt",UUID.randomUUID().toString()))
      .retrieve().body(JsonNode.class);
    String order=response.required("id").asText();
    db.update("insert into core.test_orders(provider_order,user_id,amount_paise) values(?,?,?)",order,id(user),PRICE);
    return Map.of("key",key,"order_id",order,"amount",PRICE,"currency","INR");
  }
  record Receipt(@NotBlank @Pattern(regexp="order_[A-Za-z0-9]+") String razorpay_order_id,
                 @NotBlank @Pattern(regexp="pay_[A-Za-z0-9]+") String razorpay_payment_id,
                 @NotBlank @Pattern(regexp="[a-f0-9]{64}") String razorpay_signature){}
  @PostMapping("/verify") @Transactional
  Map<String,Object> verify(@AuthenticationPrincipal Jwt user,@Valid @RequestBody Receipt receipt) throws GeneralSecurityException{
    requireTest();
    var orders=db.queryForList("""
      select provider_order from core.test_orders where provider_order=? and user_id=? and payment is null
        and created_at>now()-interval '30 minutes'
      """,String.class,receipt.razorpay_order_id(),id(user));
    if(orders.isEmpty())throw new ResponseStatusException(CONFLICT,"Order unavailable");
    String order=orders.getFirst(),payment=receipt.razorpay_payment_id();
    Mac mac=Mac.getInstance("HmacSHA256");
    mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256"));
    if(!MessageDigest.isEqual(mac.doFinal((order+"|"+payment).getBytes(StandardCharsets.UTF_8)),
        HexFormat.of().parseHex(receipt.razorpay_signature()))) throw new ResponseStatusException(FORBIDDEN);
    JsonNode result=provider.get().uri("/payments/{id}",payment).retrieve().body(JsonNode.class);
    if(!order.equals(result.path("order_id").asText()) || !payment.equals(result.path("id").asText()) ||
        !"captured".equals(result.path("status").asText()) || !"INR".equals(result.path("currency").asText()) ||
        PRICE!=result.path("amount").asInt()) throw new ResponseStatusException(CONFLICT,"Test payment not confirmed");
    if(db.update("update core.test_orders set payment=? where provider_order=? and payment is null",payment,order)!=1)
      throw new ResponseStatusException(CONFLICT);
    activate(id(user),"Razorpay TEST");
    return status(user);
  }
  @ExceptionHandler(RestClientException.class)
  @ResponseStatus(BAD_GATEWAY)
  Map<String,String> unavailable(){return Map.of("detail","Test provider unavailable");}
}