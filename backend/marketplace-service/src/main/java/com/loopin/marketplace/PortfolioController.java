package com.loopin.marketplace;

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

@RestController @RequestMapping("/api/v1/requests")
public class PortfolioController {
  private final JdbcTemplate db;
  public PortfolioController(JdbcTemplate db){this.db=db;}
  private UUID uid(Jwt jwt){return UUID.fromString(jwt.getSubject());}
  private void require(boolean ok){if(!ok)throw new ResponseStatusException(FORBIDDEN,"Permission denied");}
  private void changed(int count){if(count!=1)throw new ResponseStatusException(CONFLICT,"This action is no longer available");}
  private boolean admin(Jwt jwt){return Arrays.asList(jwt.getClaimAsString("scope").split(" ")).contains("ADMIN");}
  private void audit(Jwt jwt,String action,UUID target){
    db.update("insert into marketplace_service.audit(actor,action,target) values(?,?,?)",uid(jwt),action,target);
  }
  @org.springframework.beans.factory.annotation.Value("${AUTH_SERVICE_URL:http://localhost:8081}") String auth;
  private org.springframework.web.client.RestClient identity(Jwt jwt){
    return org.springframework.web.client.RestClient.builder().baseUrl(auth+"/api/v1/auth")
      .defaultHeaders(h->h.setBearerAuth(jwt.getTokenValue())).build();
  }
  @GetMapping("/inbox")
  Map<String,Object> inbox(@AuthenticationPrincipal Jwt jwt){
    UUID id=uid(jwt);
    return Map.of("notifications",db.queryForList("select id,message from marketplace_service.notifications where recipient=? order by created_at desc limit 25",id),
      "unread",db.queryForObject("select count(*) from marketplace_service.messages m join marketplace_service.requests r on r.id=m.request_id where not seen and sender<>? and ? in (requester_id,accepted_by)",Integer.class,id,id),
      "credits",db.queryForList("""
        select title, points, request_id as id from marketplace_service.credits c
        join marketplace_service.requests r on r.id=c.request_id where user_id=? order by c.created_at desc
        """,id));
  }
  record Listing(@NotBlank @Size(max=100) String title,@NotNull @Min(0) @Max(100000000) Long pricePaise,
    @Min(0) @Max(100000) Integer stock,@Min(0) @Max(95) int discount,@Size(max=60) String area,
    @Min(-90) @Max(90) Double lat,@Min(-180) @Max(180) Double lon,String kind){}
  @PostMapping({"/vendor/listings","/sell"}) @ResponseStatus(CREATED)
  Map<String,Object> publish(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Listing l,jakarta.servlet.http.HttpServletRequest request){
    boolean vendor=request.getRequestURI().contains("/vendor/");
    var profile=vendor?identity(jwt).get().uri("/business").retrieve().body(Map.class):Map.of();
    String kind=l.kind()==null?"Sale":l.kind();
    require(Set.of("Sale","Borrow","Group buy").contains(kind)||vendor&&"Deal".equals(kind));
    if("REJECTED".equals(profile.get("status")))throw new ResponseStatusException(FORBIDDEN);
    boolean branded=vendor&&"APPROVED".equals(profile.get("status"));
    return db.queryForMap("""
      insert into marketplace_service.listings(owner_id,title,price_paise,stock,discount,area,location,kind,business,radius)
      values (?,?,?,?,?,?,ST_Point(round(?::numeric,2)::float8,round(?::numeric,2)::float8,4326),?,?,?) returning id
      """,uid(jwt),l.title(),l.pricePaise(),l.stock()==null?1:l.stock(),l.discount(),branded?profile.get("area"):l.area(),
      branded?profile.get("lon"):l.lon(),branded?profile.get("lat"):l.lat(),kind,branded?profile.get("name"):null,branded?profile.get("radius"):100);
  }
  @GetMapping("/listings")
  List<Map<String,Object>> listings(@AuthenticationPrincipal Jwt jwt,@RequestParam(required=false) Double lat,
      @RequestParam(required=false) Double lon,@RequestParam(defaultValue="8") int km,@RequestParam(defaultValue="false") boolean mine){
    if((lat==null)!=(lon==null)||km<1||km>100)throw new ResponseStatusException(BAD_REQUEST);
    return db.queryForList("""
      select id,title,price_paise as price,stock,kind,discount,area,business,active,moderated,owner_id=? as mine,
      st_x(location::geometry) lon,st_y(location::geometry) lat,st_distance(location,pt)/1000 distance
      from marketplace_service.listings cross join (select st_point(?::float8,?::float8,4326)::geography pt) g
      where case when ? then owner_id=? else active and not moderated and stock>0
       and (pt is null or st_dwithin(location,pt,least(?,radius)*1000)) end order by distance,created_at desc limit 100
      """,uid(jwt),lon,lat,mine,uid(jwt),km);
  }
  record Stock(@Min(0) @Max(100000) int stock,boolean active){}
  @PostMapping("/listings/{id}/stock") @ResponseStatus(NO_CONTENT)
  void stock(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Stock s){
    changed(db.update("update marketplace_service.listings set stock=?,active=? where id=? and owner_id=? and not moderated",s.stock(),s.active(),id,uid(jwt)));
  }
  @PostMapping("/listings/{id}/order") @Transactional @ResponseStatus(CREATED)
  public Map<String,Object> order(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    changed(db.update("update marketplace_service.listings set stock=stock-1 where id=? and stock>0 and active and not moderated and owner_id<>?",id,uid(jwt)));
    var rows=db.queryForList("""
      insert into marketplace_service.orders(item,buyer,price_paise)
      select id,?,(price_paise*(100-discount)+50)/100 from marketplace_service.listings where id=?
      on conflict do nothing returning id
      """,uid(jwt),id);
    changed(rows.size());return rows.getFirst();
  }
  @GetMapping("/orders")
  List<Map<String,Object>> orders(@AuthenticationPrincipal Jwt jwt){
    return db.queryForList("""
      select o.id,title,kind,o.price_paise as price,o.status,owner_id=? as seller,
       (select count(*) from marketplace_service.orders z where z.item=l.id and z.status<>'CANCELLED') as participants
      from marketplace_service.orders o join marketplace_service.listings l on l.id=o.item
      where owner_id=? or buyer=? order by o.created_at desc limit 100
      """,uid(jwt),uid(jwt),uid(jwt));
  }
  @Transactional @PostMapping("/orders/{id}/{action:ready|collect|return|cancel}") @ResponseStatus(NO_CONTENT)
  public void advance(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable String action){
    var rows=db.queryForList("""
      select item,status,kind,buyer,owner_id from marketplace_service.orders o join marketplace_service.listings l on l.id=item where o.id=? for update of o
      """,id);
    changed(rows.size());var o=rows.getFirst();
    boolean seller=uid(jwt).equals(o.get("owner_id")),buyer=uid(jwt).equals(o.get("buyer"));
    String next=switch(action){
      case "ready"->{require(seller&&"PLACED".equals(o.get("status")));yield "READY";}
      case "collect"->{require(buyer&&"READY".equals(o.get("status")));yield "Borrow".equals(o.get("kind"))?"BORROWED":"COMPLETED";}
      case "return"->{require(seller&&"BORROWED".equals(o.get("status")));yield "RETURNED";}
      default->{require((buyer||seller)&&"PLACED".equals(o.get("status")));yield "CANCELLED";}
    };
    if(action.equals("cancel")||action.equals("return")) db.update("update marketplace_service.listings set stock=stock+1 where id=?",o.get("item"));
    db.update("update marketplace_service.orders set status=? where id=?",next,id);
  }
  @GetMapping("/vendor/analytics")
  Map<String,Object> analytics(@AuthenticationPrincipal Jwt jwt){
    return db.queryForMap("""
      select count(*) as orders,coalesce(sum(o.price_paise) filter(where o.status='COMPLETED'),0) sales
      from marketplace_service.orders o join marketplace_service.listings l on l.id=o.item where owner_id=?
      """,uid(jwt));
  }
  @GetMapping("/admin/stats")
  Map<String,Object> stats(){
    return db.queryForMap("select count(*) as total,count(*) filter(where status='COMPLETED') as completed from marketplace_service.requests");
  }
  @GetMapping("/admin/{module}")
  List<Map<String,Object>> table(@AuthenticationPrincipal Jwt jwt,@PathVariable String module,
      @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="") String filter){
    require(admin(jwt));
    String sql=switch(module){
      case "activity"->"select id,title,area,status from marketplace_service.requests";
      case "orders"->"select id,item,price_paise,status,created_at from marketplace_service.orders";
      case "products"->"select id,title,stock,case when moderated then 'HIDDEN' else 'VISIBLE' end status from marketplace_service.listings";
      case "credits"->"select request_id id,user_id,points,case when points>0 then 'AWARDED' else 'REVOKED' end status from marketplace_service.credits";
      case "audit"->"select id,actor,action status,target,created_at from marketplace_service.audit";
      default->throw new ResponseStatusException(NOT_FOUND);
    };
    return db.queryForList("select * from ("+sql+") t where strpos(lower(t::text),lower(?))>0 and (?='' or lower(t.status)=lower(?)) order by t.id limit 11 offset ?",q,filter,filter,Math.max(0,page)*10);
  }
  @PostMapping({"/admin/listings/{id}/hide","/admin/{id}/hide"}) @Transactional @ResponseStatus(NO_CONTENT)
  public void hide(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){control(jwt,id,"hide");}
  @Transactional @PostMapping("/admin/{id}/{action:restore|revoke|reinstate|cancel}") @ResponseStatus(NO_CONTENT)
  public void control(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable String action){
    require(admin(jwt));
    switch(action){
      case "hide","restore"->changed(db.update("update marketplace_service.listings set moderated=? where id=?",action.equals("hide"),id));
      case "revoke","reinstate"->changed(db.update("update marketplace_service.credits set points=? where request_id=?",action.equals("revoke")?0:10,id));
      case "cancel"->changed(db.update("update marketplace_service.requests set status='CANCELLED' where id=? and status='OPEN'",id));
      default->throw new ResponseStatusException(BAD_REQUEST);
    }
    audit(jwt,action,id);
  }
  @GetMapping("/board/{circle}")
  List<Map<String,Object>> board(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID circle){
    List<Map<String,Object>> users=identity(jwt).get().uri("/circles/{id}/roster",circle).retrieve().body(List.class);
    for(var u:users)u.put("points",db.queryForObject("select coalesce(sum(points),0) from marketplace_service.credits where user_id=?",Integer.class,UUID.fromString((String)u.get("id"))));
    users.sort(Comparator.comparingInt(u->-(Integer)u.get("points")));
    return users;
  }
  private UUID peer(Jwt jwt,UUID id,boolean complete){
    var rows=db.queryForList("""
      select case when requester_id=? then accepted_by else requester_id end from marketplace_service.requests
      where id=? and ? in (requester_id,accepted_by) and accepted_by is not null and (not ? or status='COMPLETED')
      """,UUID.class,uid(jwt),id,uid(jwt),complete);
    require(!rows.isEmpty());return rows.getFirst();
  }
  record Review(@Min(1) @Max(5) int stars,@NotBlank @Size(max=250) String body){}
  @PostMapping("/{id}/review") @ResponseStatus(NO_CONTENT)
  void review(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@RequestBody @Valid Review r){
    changed(db.update("insert into marketplace_service.reviews values(?,?,?,?,?) on conflict do nothing",id,uid(jwt),peer(jwt,id,true),r.stars(),r.body()));
  }
  @GetMapping("/reviews")
  List<Map<String,Object>> reviews(@AuthenticationPrincipal Jwt jwt){
    return db.queryForList("select request_id as id,stars,body from marketplace_service.reviews where subject=?",uid(jwt));
  }
  @PostMapping("/reliability")
  List<Map<String,Object>> scores(@RequestBody List<UUID> ids){
    if(ids.isEmpty()||ids.size()>200)return List.of();
    return db.queryForList("select subject as id,avg(stars)::float8 as rating from marketplace_service.reviews where subject in ("+
      String.join(",",Collections.nCopies(ids.size(),"?"))+") group by subject",ids.toArray());
  }
  @PostMapping("/{id}/{action:block|unblock}") @ResponseStatus(NO_CONTENT)
  void block(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable String action){
    UUID target=peer(jwt,id,false);
    if(action.equals("block"))db.update("insert into marketplace_service.blocks values(?,?) on conflict do nothing",uid(jwt),target);
    else db.update("delete from marketplace_service.blocks where actor=? and target=?",uid(jwt),target);
  }
  @GetMapping("/{id}/messages")
  List<Map<String,Object>> messages(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    peer(jwt,id,false);
    return db.queryForList("select id,body,sender=? as mine,sent from marketplace_service.messages where request_id=? order by sent",uid(jwt),id);
  }

}