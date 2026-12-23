package com.loopin.auth;

import java.util.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController @RequestMapping("/api/v1/auth/files")
public class PrivateFiles {
  private final JdbcTemplate db;
  public PrivateFiles(JdbcTemplate db){this.db=db;}
  private UUID uid(Jwt jwt){return UUID.fromString(jwt.getSubject());}
  private void require(boolean ok){if(!ok)throw new ResponseStatusException(FORBIDDEN,"Permission denied");}
  private void changed(int count){if(count!=1)throw new ResponseStatusException(CONFLICT,"This action is no longer available");}
  private boolean admin(Jwt jwt){return Arrays.asList(jwt.getClaimAsString("scope").split(" ")).contains("ADMIN");}
  private void audit(Jwt jwt,String action,UUID target){
    db.update("insert into core.audit(actor,action,target) values(?,?,?)",uid(jwt),action,target);
  }
  @org.springframework.beans.factory.annotation.Value("${DEMO_ONLY:false}") boolean demo;
  @GetMapping
  List<Map<String,Object>> list(@AuthenticationPrincipal Jwt user){
    require(!demo);
    return db.queryForList("select id,label,octet_length(content) as bytes from core.private_files where owner_id=? order by created_at desc",uid(user));
  }
  @PostMapping @ResponseStatus(CREATED) @Transactional
  public Map<String,Object> upload(@AuthenticationPrincipal Jwt user,@RequestParam org.springframework.web.multipart.MultipartFile file) throws java.io.IOException{
    require(!demo);
    db.queryForObject("select id from core.users where id=? for update",UUID.class,uid(user));
    if(db.queryForObject("select count(*) from core.private_files where owner_id=?",Integer.class,uid(user))>=10)
      throw new ResponseStatusException(CONFLICT,"File limit reached");
    String name=Objects.toString(file.getOriginalFilename(),"").replaceAll("[^a-zA-Z0-9_. -]","_");
    byte[] bytes=file.getBytes();
    if(bytes.length==0||bytes.length>1048576||name.length()>90||!name.toLowerCase(Locale.ROOT).endsWith(".txt")
       ||!Arrays.equals(bytes,new String(bytes,java.nio.charset.StandardCharsets.UTF_8).getBytes(java.nio.charset.StandardCharsets.UTF_8)))
      throw new ResponseStatusException(BAD_REQUEST,"Choose a UTF-8 .txt file up to 1 MB");
    return db.queryForMap("insert into core.private_files(owner_id,label,content) values(?,?,?) returning id",uid(user),name,bytes);
  }
  @GetMapping("/{id}")
  org.springframework.http.ResponseEntity<byte[]> download(@AuthenticationPrincipal Jwt user,@PathVariable UUID id){
    require(!demo);
    var rows=db.queryForList("select content from core.private_files where id=? and owner_id=?",byte[].class,id,uid(user));
    if(rows.isEmpty())throw new ResponseStatusException(NOT_FOUND);
    return org.springframework.http.ResponseEntity.ok().header("Content-Disposition","attachment; filename=loopin.txt")
      .header("Cache-Control","no-store").contentType(org.springframework.http.MediaType.APPLICATION_OCTET_STREAM).body(rows.getFirst());
  }
  @DeleteMapping("/{id}") @ResponseStatus(NO_CONTENT)
  void remove(@AuthenticationPrincipal Jwt user,@PathVariable UUID id){
    require(!demo);
    changed(db.update("delete from core.private_files where id=? and owner_id=?",id,uid(user)));
  }

}