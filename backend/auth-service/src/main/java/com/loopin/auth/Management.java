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

@RestController @RequestMapping("/api/v1/auth")
public class Management {
  private final JdbcTemplate db;
  public Management(JdbcTemplate db){this.db=db;}
  private UUID uid(Jwt jwt){return UUID.fromString(jwt.getSubject());}
  private void require(boolean ok){if(!ok)throw new ResponseStatusException(FORBIDDEN,"Permission denied");}
  private void changed(int count){if(count!=1)throw new ResponseStatusException(CONFLICT,"This action is no longer available");}
  private boolean admin(Jwt jwt){return Arrays.asList(jwt.getClaimAsString("scope").split(" ")).contains("ADMIN");}
  private void audit(Jwt jwt,String action,UUID target){
    db.update("insert into core.audit(actor,action,target) values(?,?,?)",uid(jwt),action,target);
  }
  @org.springframework.beans.factory.annotation.Value("${DEMO_ONLY:false}") boolean demo;
  record Name(@NotBlank @Size(max=50) String name){}
  @PostMapping("/profile") @ResponseStatus(NO_CONTENT)
  void profile(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Name data){
    changed(db.update("update core.users set display_name=? where id=?",data.name(),uid(jwt)));
  }
  record Vendor(@NotBlank @Size(max=80) String name,@NotBlank @Size(max=60) String area,
    @Min(-90) @Max(90) double lat,@Min(-180) @Max(180) double lon,@Min(1) @Max(100) int radius){}
  @PostMapping("/business") @ResponseStatus(NO_CONTENT)
  void apply(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Vendor data){
    changed(db.update("""
      insert into core.vendor_profiles(uid,name,area,lat,lon,radius) values(?,?,?,round(?::numeric,2),round(?::numeric,2),?)
      on conflict(uid) do update set name=excluded.name,area=excluded.area,lat=excluded.lat,lon=excluded.lon,radius=excluded.radius
      """,uid(jwt),data.name(),data.area(),data.lat(),data.lon(),data.radius()));
  }
  @GetMapping("/business")
  Map<String,Object> business(@AuthenticationPrincipal Jwt jwt){
    return db.queryForList("select * from core.vendor_profiles where uid=?",uid(jwt)).stream().findFirst().orElse(Map.of());
  }
  record Report(@NotNull UUID target,@NotBlank @Size(max=500) String reason){}
  @PostMapping("/reports") @ResponseStatus(CREATED)
  Map<String,Object> report(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Report data){
    return db.queryForMap("insert into core.reports(reporter,target,reason) values(?,?,?) returning id",uid(jwt),data.target(),data.reason());
  }
  @GetMapping("/admin/overview")
  Map<String,Object> summary(@AuthenticationPrincipal Jwt jwt){
    require(admin(jwt));
    return db.queryForMap("""
      select (select count(*) from core.users) as users,(select count(*) from core.communities where not archived) as circles,
       (select count(*) from core.vendor_profiles where status='APPROVED') as vendors,
       (select count(*) from core.demo_plans where expires_at>now()) as subscribers,
       (select count(*) from core.reports where status='OPEN') as reports
      """);
  }
  @GetMapping("/admin/{module}")
  List<Map<String,Object>> table(@AuthenticationPrincipal Jwt jwt,@PathVariable String module,
      @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String filter){
    require(admin(jwt));
    String sql=switch(module){
      case "users"->"select id,display_name as name,email,array_to_string(roles,',') roles,case when suspended then 'SUSPENDED' else 'ACTIVE' end status from core.users";
      case "circles"->"select id,name,area,kind,case when archived then 'ARCHIVED' else 'ACTIVE' end status from core.communities";
      case "vendors"->"select uid id,name,area,status from core.vendor_profiles";
      case "reports"->"select id,reason,target,reporter,status from core.reports";
      case "subscriptions"->"select user_id id,source,expires_at,case when expires_at>now() then 'ACTIVE' else 'EXPIRED' end status from core.demo_plans";
      case "audit"->"select id,actor,action as status,target,created_at from core.audit";
      default->throw new ResponseStatusException(NOT_FOUND);
    };
    return db.queryForList("select * from ("+sql+") t where strpos(lower(t::text),lower(?))>0 and (?='' or lower(t.status)=lower(?)) order by t.id limit 11 offset ?",q,filter,filter,Math.max(0,page)*10);
  }
  @Transactional @PostMapping("/admin/{id}/{action}") @ResponseStatus(NO_CONTENT)
  public void control(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable String action){
    require(admin(jwt));
    if(demo&&Set.of("suspend","promote","demote","reject").contains(action))throw new ResponseStatusException(FORBIDDEN,"Sandbox identities are protected");
    switch(action){
      case "suspend","restore","promote","demote","approve","reject" -> {
        require(!uid(jwt).equals(id));
        if(action.equals("suspend")||action.equals("restore"))
          changed(db.update("update core.users set suspended=? where id=?",action.equals("suspend"),id));
        else{
          boolean vendor=action.equals("approve")||action.equals("reject");
          if(vendor)changed(db.update("update core.vendor_profiles set status=? where uid=?",action.equals("approve")?"APPROVED":"REJECTED",id));
          String role=vendor?"VENDOR":"ADMIN";
          if(action.equals("promote")||action.equals("approve"))
            changed(db.update("update core.users set roles=array_append(array_remove(roles,?::text),?::text) where id=?",role,role,id));
          else changed(db.update("update core.users set roles=array_remove(roles,?::text) where id=?",role,id));
        }
        if(action.equals("suspend"))db.update("delete from core.sessions where user_id=?",id);
      }
      case "archive","reopen"->changed(db.update("update core.communities set archived=? where id=?",action.equals("archive"),id));
      case "resolve"->changed(db.update("update core.reports set status='CLOSED' where id=? and status='OPEN'",id));
      case "expire"->changed(db.update("update core.demo_plans set expires_at=now() where user_id=?",id));
      default->throw new ResponseStatusException(NOT_FOUND);
    }
    audit(jwt,action,id);
  }
}