package com.loopin.gateway;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;


@Configuration
class SecurityConfig {
  @Bean SecretKeySpec key(@Value("${JWT_SECRET}") String secret) {
    if (secret.length()<48) throw new IllegalStateException("Set a random JWT_SECRET of at least 48 characters");
    return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256");
  }
  @Bean ReactiveJwtDecoder decoder(SecretKeySpec key) {
    var decoder = NimbusReactiveJwtDecoder.withSecretKey(key).build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("loopin"));
    return decoder;
  }
  
  @Bean SecurityWebFilterChain security(ServerHttpSecurity http) {
    return http.csrf(c->c.disable())
      
      .authorizeExchange(rules->rules
        .pathMatchers("/actuator/health","/api/v1/auth/register","/api/v1/auth/demo/*","/api/v1/auth/recovery","/api/v1/auth/redeem","/api/v1/auth/login","/api/v1/auth/refresh","/api/v1/auth/logout").permitAll()
        .pathMatchers("/api/v1/requests/admin/**","/api/v1/auth/admin/**","/api/v1/trips/admin/**").hasAuthority("SCOPE_ADMIN")
        .pathMatchers("/api/v1/requests/vendor/**").hasAnyAuthority("SCOPE_VENDOR","SCOPE_ADMIN")
        .anyExchange().hasAnyAuthority("SCOPE_USER","SCOPE_VENDOR","SCOPE_ADMIN"))
      .oauth2ResourceServer(o->o.jwt(Customizer.withDefaults())).build();
  }
}