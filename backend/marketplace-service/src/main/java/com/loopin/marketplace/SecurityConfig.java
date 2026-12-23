package com.loopin.marketplace;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;


@Configuration
class SecurityConfig {
  @Bean SecretKeySpec key(@Value("${JWT_SECRET}") String secret) {
    if (secret.length()<48) throw new IllegalStateException("Set a random JWT_SECRET of at least 48 characters");
    return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8),"HmacSHA256");
  }
  @Bean JwtDecoder decoder(SecretKeySpec key) {
    var decoder = NimbusJwtDecoder.withSecretKey(key).build();
    decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer("loopin"));
    return decoder;
  }
  
  @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
    return http.csrf(c->c.disable())
      .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(rules->rules
        .requestMatchers("/actuator/health").permitAll()
        .requestMatchers("/api/v1/requests/admin/**").hasAuthority("SCOPE_ADMIN")
        .requestMatchers("/api/v1/requests/vendor/**").hasAnyAuthority("SCOPE_VENDOR","SCOPE_ADMIN")
        .anyRequest().hasAnyAuthority("SCOPE_USER","SCOPE_VENDOR","SCOPE_ADMIN"))
      .oauth2ResourceServer(o->o.jwt(Customizer.withDefaults())).build();
  }
}