package com.loopin.trip;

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

@RestController @RequestMapping("/api/v1/trips")
public class TripAdmin {
  private final JdbcTemplate db;
  public TripAdmin(JdbcTemplate db){this.db=db;}
  private UUID uid(Jwt jwt){return UUID.fromString(jwt.getSubject());}
  private void require(boolean ok){if(!ok)throw new ResponseStatusException(FORBIDDEN,"Permission denied");}
  private void changed(int count){if(count!=1)throw new ResponseStatusException(CONFLICT,"This action is no longer available");}
  private boolean admin(Jwt jwt){return Arrays.asList(jwt.getClaimAsString("scope").split(" ")).contains("ADMIN");}
  private void audit(Jwt jwt,String action,UUID target){
    db.update("insert into trip_service.audit(actor,action,target) values(?,?,?)",uid(jwt),action,target);
  }
  @GetMapping("/admin/{module}")
  List<Map<String,Object>> table(@AuthenticationPrincipal Jwt jwt,@PathVariable String module,
      @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String filter){
    require(admin(jwt));
    String sql=switch(module){
      case "activity"->"select id,title,area,status,departure_at,capacity,accepted_count from trip_service.trips";
      case "audit"->"select id,actor,action status,target,created_at from trip_service.audit";
      default->throw new ResponseStatusException(NOT_FOUND);
    };
    return db.queryForList("select * from ("+sql+") t where strpos(lower(t::text),lower(?))>0 and (?='' or lower(t.status)=lower(?)) order by t.id limit 11 offset ?",q,filter,filter,Math.max(0,page)*10);
  }
  @PostMapping("/admin/{id}/cancel") @Transactional @ResponseStatus(NO_CONTENT)
  public void cancel(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    require(admin(jwt));
    changed(db.update("update trip_service.trips set status='CANCELLED' where id=? and status='OPEN'",id));
    audit(jwt,"cancel",id);
  }
}