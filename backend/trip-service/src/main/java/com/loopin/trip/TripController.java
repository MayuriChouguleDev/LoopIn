package com.loopin.trip;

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
@RequestMapping("/api/v1/trips")
public class TripController {
  private final JdbcTemplate db;
  public TripController(JdbcTemplate db){this.db=db;}
  record Create(@NotBlank @Size(max=120) String title,@NotBlank @Size(max=32) String category,
    @Size(max=240) String detail,@Size(max=60) String area,
    @Min(-90) @Max(90) Double lat,@Min(-180) @Max(180) Double lon,
    @NotNull @Future OffsetDateTime departureAt, @Min(1) @Max(100) int capacity){}

  private static final String READ="""
    select id,title,category,area,detail,status,created_at as "createdAt",
    owner_id as "ownerId",owner_id=? as mine,exists(select 1 from trip_service.members m where m.trip_id=a.id and m.user_id=?) as joined,
    capacity,accepted_count as "acceptedCount",departure_at as "departureAt",
    round(ST_Y(destination::geometry)::numeric,2) as lat,round(ST_X(destination::geometry)::numeric,2) as lon
    from trip_service.trips a where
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
    String where="status='OPEN' and departure_at>now() and accepted_count<capacity";
    if(history){
      where="(owner_id=? or exists(select 1 from trip_service.members m where m.trip_id=a.id and m.user_id=?))";
      args.add(user); args.add(user);
    }
    if(!q.isBlank()){where+=" and strpos(lower(concat_ws(' ',title,area,detail)),lower(?))>0";args.add(q);}
    if(!category.isBlank()){where+=" and category=?";args.add(category);}
    if((lat==null)!=(lon==null)) throw new ResponseStatusException(BAD_REQUEST,"Supply both coordinates");
    if(lat!=null){
      where+=" and ST_DWithin(destination,ST_SetSRID(ST_MakePoint(?,?),4326)::geography,?)";
      Collections.addAll(args,lon,lat,km*1000);
    }
    String order="created_at desc";
    String select=READ;
    if(lat!=null){
      select=READ.replace("select id,title","select ST_Distance(destination,ST_Point(?,?,4326)::geography)/1000 as distance,id,title");
      args.addAll(0,List.of(lon,lat));
      order="distance,created_at desc";
    }
    return db.queryForList(select+where+" order by "+order+" limit 100",args.toArray());
  }
  @PostMapping("/{id}/reserve/{request}/{buyer}") @Transactional @ResponseStatus(NO_CONTENT)
  public void reserve(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable UUID request,@PathVariable UUID buyer,
      @RequestHeader("X-LoopIn-Service") String service,@org.springframework.beans.factory.annotation.Value("${INTERNAL_KEY:disabled}") String key){
    if(key.length()<40||!key.equals(service))throw new ResponseStatusException(FORBIDDEN);
    if(db.queryForObject("select exists(select from trip_service.members where trip_id=? and reservation=? and user_id=?)",Boolean.class,id,request,buyer))return;
    if(db.update("update trip_service.trips set accepted_count=accepted_count+1 where id=? and owner_id=? and status='OPEN' and departure_at>now() and accepted_count<capacity",id,uid(jwt))!=1||
      db.update("insert into trip_service.members(trip_id,user_id,reservation) values(?,?,?) on conflict do nothing",id,buyer,request)!=1)
      throw new ResponseStatusException(CONFLICT,"Trip full, closed or already joined");
  }
  @GetMapping("/{id}")
  public Map<String,Object> detail(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    var rows=db.queryForList(READ+"id=?",uid(jwt),uid(jwt),id);
    if(rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND,"Activity not found");
    return rows.getFirst();
  }
  @PostMapping @ResponseStatus(CREATED) @Transactional
  public Map<String,Object> create(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Create c){
    UUID id=UUID.randomUUID(),user=uid(jwt);
    if((c.lat()==null)!=(c.lon()==null)) throw new ResponseStatusException(BAD_REQUEST,"Supply both coordinates");
    db.update("""
      insert into trip_service.trips(id,owner_id,title,category,detail,area,departure_at,capacity,destination)
      values(?,?,?,?,?,?,?,?,ST_SetSRID(ST_MakePoint(?,?),4326)::geography)
      """,id,user,c.title().strip(),c.category(),c.detail(),c.area(),c.departureAt(),c.capacity(),
        approximate(c.lon()),approximate(c.lat()));
    
    return detail(jwt,id);
  }
  private Double approximate(Double value){return value==null?null:Math.round(value*100)/100.0;}

  @PostMapping("/{id}/join") @Transactional
  public Map<String,Object> participate(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    UUID user=uid(jwt);
    var item=detail(jwt,id);
    if(Boolean.TRUE.equals(item.get("mine"))) throw new ResponseStatusException(FORBIDDEN,"You own this activity");
    int changed=db.update("""
      update trip_service.trips set accepted_count=accepted_count+1,updated_at=now()
      where id=? and status='OPEN' and departure_at>now() and accepted_count<capacity
      """,id);
    if(changed!=1) throw new ResponseStatusException(CONFLICT,"No longer available");
    if(db.update("insert into trip_service.members(trip_id,user_id) values(?,?) on conflict do nothing",id,user)!=1)
      throw new ResponseStatusException(CONFLICT,"Already joined");
    return detail(jwt,id);
  }
  @PostMapping("/{id}/cancel") @Transactional
  public Map<String,Object> cancel(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    if(!Boolean.TRUE.equals(detail(jwt,id).get("mine"))) throw new ResponseStatusException(FORBIDDEN,"Owner only");
    if(db.update("update trip_service.trips set status='CANCELLED',updated_at=now() where id=? and status='OPEN'",id)!=1)
      throw new ResponseStatusException(CONFLICT,"Already closed");
    return detail(jwt,id);
  }
}