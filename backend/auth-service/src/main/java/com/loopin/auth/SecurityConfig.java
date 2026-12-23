package com.loopin.auth;

import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import com.nimbusds.jose.jwk.source.ImmutableSecret;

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
  @Bean BCryptPasswordEncoder passwords(){return new BCryptPasswordEncoder(12);}
  @Bean JwtEncoder encoder(SecretKeySpec key){return new NimbusJwtEncoder(new ImmutableSecret<>(key));}
  @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
    return http.csrf(c->c.disable())
      .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(rules->rules
        .requestMatchers("/actuator/health","/api/v1/auth/register","/api/v1/auth/demo/*","/api/v1/auth/recovery","/api/v1/auth/redeem","/api/v1/auth/login","/api/v1/auth/refresh","/api/v1/auth/logout").permitAll()
        .requestMatchers("/api/v1/requests/admin/**","/api/v1/auth/admin/**","/api/v1/trips/admin/**").hasAuthority("SCOPE_ADMIN")
        .requestMatchers("/api/v1/requests/vendor/**").hasAnyAuthority("SCOPE_VENDOR","SCOPE_ADMIN")
        .anyRequest().hasAnyAuthority("SCOPE_USER","SCOPE_VENDOR","SCOPE_ADMIN"))
      .oauth2ResourceServer(o->o.jwt(Customizer.withDefaults())).build();
  }
}