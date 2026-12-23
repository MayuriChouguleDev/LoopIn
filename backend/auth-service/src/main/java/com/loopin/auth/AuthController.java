package com.loopin.auth;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import jakarta.servlet.http.HttpServletResponse;
import java.time.*;
import java.util.*;
import java.security.*;
import java.nio.charset.StandardCharsets;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
  @org.springframework.beans.factory.annotation.Value("${DEMO_ONLY:false}") boolean demo;
  private final JdbcTemplate db;
  @PostMapping("/demo/{role}")
  Map<String,Object> explore(@PathVariable String role,HttpServletResponse res){
    if(!demo || !Set.of("user","vendor","admin").contains(role) || !"loopin_demo".equals(db.queryForObject("select current_database()",String.class))) throw new ResponseStatusException(NOT_FOUND);
    return issue(db.queryForObject("select id from core.users where email=?",UUID.class,role+"@demo.invalid"),res);
  }
  private final BCryptPasswordEncoder passwords;
  private final JwtEncoder encoder;
  public AuthController(JdbcTemplate db, BCryptPasswordEncoder passwords, JwtEncoder encoder){
    this.db=db; this.passwords=passwords; this.encoder=encoder;
  }
  record Credentials(@NotBlank @Email @Size(max=254) String email,
                     @NotBlank @Size(min=12,max=72) String password, @Size(max=50) String displayName){
    String normalized(){return email.toLowerCase(Locale.ROOT);}
    String checked(){
      if(password.getBytes(StandardCharsets.UTF_8).length>72) throw new ResponseStatusException(BAD_REQUEST,"Password exceeds 72 bytes");
      return password;
    }
  }
  @PostMapping("/register") @ResponseStatus(CREATED)
  public Map<String,Object> register(@Valid @RequestBody Credentials c){
    if(demo) throw new ResponseStatusException(FORBIDDEN,"Use Explore Demo");
    String name=c.displayName()==null || c.displayName().isBlank()?c.email().split("@")[0]:c.displayName().strip();
    var rows=db.queryForList("insert into core.users(email,display_name,password_hash) values(?,?,?) on conflict(email) do nothing returning id,email,display_name as name",
      c.normalized(),name,passwords.encode(c.checked()));
    if(rows.isEmpty()) throw new ResponseStatusException(CONFLICT,"Email already registered");
    return rows.getFirst();
  }

  @GetMapping("/me")
  public Map<String,Object> me(@AuthenticationPrincipal Jwt jwt){
    if(!db.queryForObject("select exists(select from core.sessions where token_hash=? and user_id=? and expires_at>now())",Boolean.class,jwt.getClaimAsString("sid"),UUID.fromString(jwt.getSubject())))throw new ResponseStatusException(UNAUTHORIZED);
    return profile(UUID.fromString(jwt.getSubject()));
  }
  private Map<String,Object> profile(UUID id){
    var data=db.queryForMap("select id,email,display_name as name,verified,suspended,array_to_string(roles,',') as roles from core.users where id=?",id);
    if(Boolean.TRUE.equals(data.get("suspended"))) throw new ResponseStatusException(FORBIDDEN,"Account suspended");
    return data;
  }

  record Mail(@NotBlank @Email @Size(max=254) String emailAddress){}
  record Redemption(@NotBlank String code,String password){}
  private void send(UUID id,String purpose){
    if(demo)return;
    db.update("delete from core.challenges where uid=? and purpose=?",id,purpose);
    String code=UUID.randomUUID().toString();
    db.update("insert into core.challenges values(?,?,?,now()+interval '15 minutes')",hash(code),id,purpose);
    try{
      java.nio.file.Files.writeString(java.nio.file.Path.of("/tmp/loopin-mail-"+id+"-"+purpose),code);
    }catch(java.io.IOException e){throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Local mailbox unavailable");}
  }
  @PostMapping("/recovery") @ResponseStatus(ACCEPTED)
  void recover(@Valid @RequestBody Mail data){
    db.queryForList("select id from core.users where email=?",UUID.class,data.emailAddress().toLowerCase(Locale.ROOT)).forEach(id->send(id,"reset"));
  }
  @PostMapping("/verify") @ResponseStatus(ACCEPTED)
  void verify(@AuthenticationPrincipal Jwt jwt){send(UUID.fromString(jwt.getSubject()),"verify");}
  @PostMapping("/redeem") @Transactional @ResponseStatus(NO_CONTENT)
  public void redeem(@Valid @RequestBody Redemption data){
    var rows=db.queryForList("delete from core.challenges where token_hash=? and expires>now() returning uid,purpose",hash(data.code()));
    if(rows.isEmpty()||demo)throw new ResponseStatusException(BAD_REQUEST,"Invalid or expired code");
    UUID id=(UUID)rows.getFirst().get("uid");
    if("verify".equals(rows.getFirst().get("purpose")))db.update("update core.users set verified=true where id=?",id);
    else{
      if(data.password()==null||data.password().isBlank()||data.password().length()<12||data.password().getBytes(StandardCharsets.UTF_8).length>72)throw new ResponseStatusException(BAD_REQUEST,"Use 12?72 bytes");
      db.update("update core.users set password_hash=? where id=?",passwords.encode(data.password()),id);
      db.update("delete from core.sessions where user_id=?",id);
    }
    db.update("delete from core.challenges where uid=?",id);
  }
  @PostMapping("/login")
  public Map<String,Object> login(@Valid @RequestBody Credentials c,HttpServletResponse res){
    var rows=db.queryForList("select id,password_hash from core.users where email=?",c.normalized());
    if(demo || rows.isEmpty() || !passwords.matches(c.checked(),(String)rows.getFirst().get("password_hash")))
      throw new ResponseStatusException(UNAUTHORIZED,"Invalid credentials");
    return issue((UUID)rows.getFirst().get("id"),res);
  }

  private String hash(String token){
    try {return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));}
    catch(NoSuchAlgorithmException e){throw new IllegalStateException(e);}
  }
  private void cookie(HttpServletResponse res,String token,long ttl){
    res.addHeader("Set-Cookie",ResponseCookie.from(demo?"demo_session":"loopin_session",token).httpOnly(true).sameSite("Strict")
      .path("/api/v1/auth").maxAge(ttl).build().toString());
  }
  private Map<String,Object> issue(UUID id,HttpServletResponse res){
    var user=profile(id);
    Instant now=Instant.now();
    String refresh=UUID.randomUUID().toString()+UUID.randomUUID();
    var claims=JwtClaimsSet.builder().issuer("loopin").subject(id.toString()).issuedAt(now)
      .expiresAt(now.plusSeconds(600)).id(UUID.randomUUID().toString())
      .claim("sid",hash(refresh)).claim("scope",user.get("roles").toString().replace(',',' ')).build();
    String access=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
    db.update("insert into core.sessions values(?,?,now()+interval '7 days')",hash(refresh),id);
    cookie(res,refresh,604800);
    return Map.of("accessToken",access,"user",user);
  }
  @PostMapping("/refresh") @Transactional
  public Map<String,Object> refresh(@CookieValue(value="${SESSION_COOKIE:loopin_session}",defaultValue="") String token,HttpServletResponse res){
    var ids=db.queryForList("delete from core.sessions where token_hash=? and expires_at>now() returning user_id",UUID.class,hash(token));
    if(ids.isEmpty()) throw new ResponseStatusException(UNAUTHORIZED,"Sign in again");
    return issue(ids.getFirst(),res);
  }
  @PostMapping("/logout") @ResponseStatus(NO_CONTENT)
  public void logout(@CookieValue(value="${SESSION_COOKIE:loopin_session}",defaultValue="") String token,HttpServletResponse res){
    db.update("delete from core.sessions where token_hash=?",hash(token));
    cookie(res,"",0);
  }
}