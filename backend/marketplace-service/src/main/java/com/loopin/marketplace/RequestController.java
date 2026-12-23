package com.loopin.marketplace;

import java.util.*;
import java.time.OffsetDateTime;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.validation.annotation.Validated;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController @Validated
@RequestMapping("/api/v1/requests")
public class RequestController {
  private final JdbcTemplate db;
  public RequestController(JdbcTemplate db){this.db=db;}
  @org.springframework.beans.factory.annotation.Value("${INTERNAL_KEY:disabled}") String key;
  @org.springframework.beans.factory.annotation.Value("${TRIP_SERVICE_URL:http://127.0.0.1:8083}") String trips;
  private org.springframework.web.client.RestClient trip(Jwt jwt){
    return org.springframework.web.client.RestClient.builder().baseUrl(trips+"/api/v1/trips")
      .defaultHeaders(h->{h.setBearerAuth(jwt.getTokenValue());h.set("X-LoopIn-Service",key);}).build();
  }
  record Create(UUID tripId,@NotBlank @Size(max=120) String title,@NotBlank @Size(max=32) String category,
    @Size(max=240) String detail,@Size(max=60) String area,
    @Min(-90) @Max(90) Double lat,@Min(-180) @Max(180) Double lon,
    @NotNull @Min(0) @Max(100000000) Long budgetPaise, @Future OffsetDateTime deadlineAt){}

  private static final String READ="""
    select id,title,category,area,detail,status,created_at as "createdAt",
    trip_id as "tripId",trip_owner as "tripOwner",requester_id as "requesterId",requester_id=? as mine,coalesce(accepted_by=?,false) as joined,
    budget_paise as "budgetPaise", deadline_at as "deadlineAt",
    round(ST_Y(pickup_area::geometry)::numeric,2) as lat,round(ST_X(pickup_area::geometry)::numeric,2) as lon
    from marketplace_service.requests a where
    """;
  private UUID uid(Jwt jwt){return UUID.fromString(jwt.getSubject());}

  @GetMapping
  public List<Map<String,Object>> list(@AuthenticationPrincipal Jwt jwt,
    @RequestParam(defaultValue="false") boolean history,@RequestParam(defaultValue="") String q,
    @RequestParam(defaultValue="") String category,@RequestParam(required=false) @Min(-90) @Max(90) Double lat,
    @RequestParam(required=false) @Min(-180) @Max(180) Double lon,
    @RequestParam(defaultValue="8") @Min(1) @Max(100) int km){
    UUID user=uid(jwt);
    var args=new ArrayList<Object>(List.of(user,user));
    String where="status='OPEN' and (deadline_at is null or deadline_at>now())";
    if(history){
      where="(requester_id=? or coalesce(accepted_by=?,false))";
      args.add(user); args.add(user);
    }
    if(!history)where+=" and trip_id is null";
    else {where="("+where+" or trip_owner=?)"; args.add(user);}
    if(!q.isBlank()){where+=" and strpos(lower(concat_ws(' ',title,area,detail)),lower(?))>0";args.add(q);}
    if(!category.isBlank()){where+=" and category=?";args.add(category);}
    if((lat==null)!=(lon==null)) throw new ResponseStatusException(BAD_REQUEST,"Supply both coordinates");
    if(lat!=null){
      where+=" and ST_DWithin(pickup_area,ST_SetSRID(ST_MakePoint(?,?),4326)::geography,?)";
      Collections.addAll(args,lon,lat,km*1000);
    }
    String order="created_at desc";
    String select=READ;
    if(lat!=null){
      select=READ.replace("select id,title","select ST_Distance(pickup_area,ST_Point(?,?,4326)::geography)/1000 as distance,id,title");
      args.addAll(0,List.of(lon,lat));
      order="distance,created_at desc";
    }
    return db.queryForList(select+where+" order by "+order+" limit 100",args.toArray());
  }
  @GetMapping("/{id}")
  public Map<String,Object> detail(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    var rows=db.queryForList(READ+"id=?",uid(jwt),uid(jwt),id);
    if(rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND,"Activity not found");
    var row=rows.getFirst();
    if(row.get("tripId")!=null&&!uid(jwt).equals(row.get("tripOwner"))&&!uid(jwt).equals(row.get("requesterId")))throw new ResponseStatusException(FORBIDDEN);
    return row;
  }
  @PostMapping @ResponseStatus(CREATED) @Transactional
  public Map<String,Object> create(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Create c){
    UUID id=UUID.randomUUID(),user=uid(jwt);
    if((c.lat()==null)!=(c.lon()==null)) throw new ResponseStatusException(BAD_REQUEST,"Supply both coordinates");
    db.update("""
      insert into marketplace_service.requests(id,requester_id,title,category,detail,area,budget_paise,deadline_at,pickup_area)
      values(?,?,?,?,?,?,?,?,ST_SetSRID(ST_MakePoint(?,?),4326)::geography)
      """,id,user,c.title().strip(),c.category(),c.detail(),c.area(),c.budgetPaise(),c.deadlineAt(),
        approximate(c.lon()),approximate(c.lat()));
    if(c.tripId()!=null){
      Map<?,?> t=trip(jwt).get().uri("/{id}",c.tripId()).retrieve().body(Map.class);
      if(Boolean.TRUE.equals(t.get("mine"))||Boolean.TRUE.equals(t.get("joined"))||!"OPEN".equals(t.get("status")))throw new ResponseStatusException(CONFLICT,"Not eligible");
      db.update("update marketplace_service.requests set trip_id=?,trip_owner=? where id=?",c.tripId(),UUID.fromString(t.get("ownerId").toString()),id);
    }
    event(id,user,"request.created");
    return detail(jwt,id);
  }
  private Double approximate(Double value){return value==null?null:Math.round(value*100)/100.0;}

  @PostMapping("/{id}/accept") @Transactional
  public Map<String,Object> participate(@RequestHeader(value="X-Correlation-Id",required=false) String correlation,@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    UUID user=uid(jwt);
    var item=detail(jwt,id);
    if(Boolean.TRUE.equals(item.get("mine"))) throw new ResponseStatusException(FORBIDDEN,"You own this activity");
    int changed=db.update("""
      update marketplace_service.requests set status='ACCEPTED',accepted_by=?,updated_at=now()
      where id=? and status='OPEN' and (deadline_at is null or deadline_at>now()) and exclusive
      """,user,id);
    if(changed!=1) throw new ResponseStatusException(CONFLICT,"No longer available");
    if(db.queryForObject("select exists(select from marketplace_service.blocks where (actor=? and target=?) or (target=? and actor=?))",Boolean.class,user,item.get("requesterId"),user,item.get("requesterId")))throw new ResponseStatusException(FORBIDDEN);
    if(item.get("tripId")!=null){
      try{trip(jwt).post().uri("/{id}/reserve/{rid}/{buyer}",item.get("tripId"),id,item.get("requesterId")).retrieve().toBodilessEntity();}
      catch(org.springframework.web.client.RestClientException e){throw new ResponseStatusException(CONFLICT,"Trip unavailable or already joined");}
    }
    event(id,user,"request.accepted");
    notifyParticipant(id,user,(UUID)item.get("requesterId"),"request.accepted",correlation);
    return detail(jwt,id);
  }
  @PostMapping("/{id}/complete") @Transactional
  public Map<String,Object> complete(@PathVariable UUID id,@AuthenticationPrincipal Jwt jwt,
      @RequestHeader(value="X-Correlation-Id",required=false) String correlation){
    UUID user=uid(jwt);
    if(!Boolean.TRUE.equals(detail(jwt,id).get("mine"))) throw new ResponseStatusException(FORBIDDEN,"Requester only");
    var helpers=db.queryForList("""
        update marketplace_service.requests set status='COMPLETED',updated_at=now()
        where id=? and status='ACCEPTED' returning accepted_by
        """,UUID.class,id);
    if(helpers.isEmpty()) throw new ResponseStatusException(CONFLICT,"Request must be accepted first");
    UUID helper=helpers.getFirst();
    db.update("insert into marketplace_service.credits(request_id,user_id,points) values (?,?,10)",id,helper);
    event(id,user,"request.completed");
    notifyParticipant(id,user,helper,"request.completed",correlation);
    return detail(jwt,id);
  }
  private void notifyParticipant(UUID id,UUID actor,UUID recipient,String type,String correlation){
    UUID trace;
    try{trace=UUID.fromString(correlation==null?"":correlation);}catch(IllegalArgumentException e){trace=UUID.randomUUID();}
    db.update("""
      insert into marketplace_service.outbox(request_id,actor_id,recipient,event_type,correlation_id)
      values(?,?,?,?,?)
      """,id,actor,recipient,type,trace);
  }
  private void event(UUID id,UUID user,String type){
    db.update("insert into marketplace_service.request_events(request_id,event_type,actor_id) values (?,?,?)",id,type,user);
  }
}