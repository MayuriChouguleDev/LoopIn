package com.loopin.auth;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import java.time.Instant;
import java.util.UUID;

class SecurityTest {
  private final SecurityConfig config=new SecurityConfig();
  @Test void signedTokenRequiresCorrectKeyAndIssuer(){
    var key=config.key(UUID.randomUUID().toString().repeat(2));
    var encoder=config.encoder(key);
    var decoder=config.decoder(key);
    var header=JwsHeader.with(MacAlgorithm.HS256).build();
    for(String issuer:new String[]{"loopin","other"}){
      var claims=JwtClaimsSet.builder().issuer(issuer).subject("user").expiresAt(Instant.now().plusSeconds(60)).build();
      String token=encoder.encode(JwtEncoderParameters.from(header,claims)).getTokenValue();
      if(issuer.equals("loopin"))assertEquals("user",decoder.decode(token).getSubject());
      else assertThrows(JwtException.class,()->decoder.decode(token));
      assertThrows(JwtException.class,()->config.decoder(config.key("x".repeat(64))).decode(token));
    }
  }
  @Test void refusesShortKeyAndOversizedUtf8(){
    assertThrows(IllegalStateException.class,()->config.key("short"));
    assertThrows(org.springframework.web.server.ResponseStatusException.class,
      ()->new AuthController.Credentials("a@example.com","₹".repeat(25),"A").checked());
  }
}