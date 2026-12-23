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

@RestController @RequestMapping("/api/v1/auth/circles")
public class CirclesController {
  private final JdbcTemplate db;
  public CirclesController(JdbcTemplate db){this.db=db;}
  private UUID uid(Jwt jwt){return UUID.fromString(jwt.getSubject());}
  private void require(boolean ok){if(!ok)throw new ResponseStatusException(FORBIDDEN,"Permission denied");}
  private void changed(int count){if(count!=1)throw new ResponseStatusException(CONFLICT,"This action is no longer available");}
  private boolean admin(Jwt jwt){return Arrays.asList(jwt.getClaimAsString("scope").split(" ")).contains("ADMIN");}
  private void audit(Jwt jwt,String action,UUID target){
    db.update("insert into core.audit(actor,action,target) values(?,?,?)",uid(jwt),action,target);
  }
  record Circle(@NotBlank @Size(max=60) String name,@Size(max=30) String kind,boolean restricted,
                @Size(max=60) String area,@Min(-90) @Max(90) Double lat,@Min(-180) @Max(180) Double lon){}
  @GetMapping
  List<Map<String,Object>> list(@AuthenticationPrincipal Jwt jwt,@RequestParam(defaultValue="") String q,
    @RequestParam(required=false) Double lat,@RequestParam(required=false) Double lon,@RequestParam(defaultValue="8") int km){
    if((lat==null)!=(lon==null)||km<1||km>100)throw new ResponseStatusException(BAD_REQUEST);
    return db.queryForList("""
      select c.id,c.name,c.kind,c.area,c.private as restricted,c.owner_id=? as mine,
        coalesce(m.status='ACTIVE',false) as joined,coalesce(m.status='PENDING',false) as pending,
        coalesce(m.moderator and m.status='ACTIVE',false) as moderator,
        (select count(*) from core.community_memberships x where x.community_id=c.id and x.status='ACTIVE') as members,
        st_y(location::geometry) lat,st_x(location::geometry) lon,st_distance(location,point.g)/1000 as distance
      from core.communities c cross join (select ST_Point(?::float8,?::float8,4326)::geography g) point
      left join core.community_memberships m on m.community_id=c.id and m.user_id=?
      where not c.archived and strpos(lower(concat_ws(' ',name,area,kind)),lower(?))>0
        and (point.g is null or st_dwithin(c.location,point.g,?))
      order by distance,c.created_at desc limit 100
      """,uid(jwt),lon,lat,uid(jwt),q,km*1000);
  }

  @PostMapping @Transactional @ResponseStatus(CREATED)
  Map<String,UUID> create(@AuthenticationPrincipal Jwt jwt,@Valid @RequestBody Circle c){
    UUID id=UUID.randomUUID();
    db.update("""
      insert into core.communities(id,name,slug,kind,private,owner_id,area,location)
      values(?,?,?,?,?,?,?,st_point(round(?::numeric,2)::float8,round(?::numeric,2)::float8,4326))
      """,id,c.name(),id.toString(),c.kind()==null?"PUBLIC":c.kind(),c.restricted(),uid(jwt),c.area(),c.lon(),c.lat());
    db.update("insert into core.community_memberships(community_id,user_id,moderator) values(?,?,true)",id,uid(jwt));
    return Map.of("id",id);
  }
  private boolean member(Jwt jwt,UUID id,boolean mod){
    return admin(jwt)||db.queryForObject("""
      select exists(select from core.community_memberships m join core.communities c on c.id=m.community_id
        where c.id=? and not c.archived and m.user_id=? and status='ACTIVE' and (not ? or moderator))
      """,Boolean.class,id,uid(jwt),mod);
  }
  @PostMapping("/{id}/{action:join|leave}") @ResponseStatus(NO_CONTENT)
  void membership(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable String action){
    if(action.equals("leave")){
      changed(db.update("""
       update core.community_memberships set status='LEFT',moderator=false where user_id=? and community_id=?
         and status in ('ACTIVE','PENDING') and not exists(select from core.communities where id=? and owner_id=?)
       """,uid(jwt),id,id,uid(jwt)));
    }else changed(db.update("""
       insert into core.community_memberships(community_id,user_id,status)
       select id,?,case when private then 'PENDING' else 'ACTIVE' end from core.communities where id=? and not archived
       on conflict(community_id,user_id) do update set status=excluded.status where community_memberships.status='LEFT'
       """,uid(jwt),id));
  }
  @GetMapping("/{id}/members")
  List<Map<String,Object>> members(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    require(member(jwt,id,true));
    return db.queryForList("""
      select u.id,display_name as name,status,moderator from core.community_memberships m join core.users u on u.id=m.user_id
      where m.community_id=? and status in ('PENDING','ACTIVE') order by status desc,display_name
      """,id);
  }
  @Transactional @PostMapping("/{id}/members/{target}/{action:approve|remove|promote|demote}") @ResponseStatus(NO_CONTENT)
  public void manage(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable UUID target,@PathVariable String action){
    require(member(jwt,id,true));
    boolean owner=admin(jwt)||db.queryForObject("select exists(select from core.communities where id=? and owner_id=?)",Boolean.class,id,uid(jwt));
    if(action.equals("promote")||action.equals("demote"))require(owner);
    String modification=switch(action){
      case "approve"->"status='ACTIVE'"; case "remove"->"status='REMOVED',moderator=false";
      case "promote"->"moderator=true"; default->"moderator=false";};
    changed(db.update("update core.community_memberships set "+modification+
      " where community_id=? and user_id=? and (? or not moderator) and status=? and not exists(select from core.communities where id=? and owner_id=?)",
      id,target,owner,action.equals("approve")?"PENDING":"ACTIVE",id,target));
    audit(jwt,action+" in "+id,target);
  }
  record Post(@NotBlank @Size(max=600) String body,boolean announcement){}
  @PostMapping("/{id}/posts") @ResponseStatus(CREATED)
  Map<String,Object> publish(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@Valid @RequestBody Post p){
    require(member(jwt,id,p.announcement()));
    return db.queryForMap("insert into core.posts(circle,author,body,announcement) values(?,?,?,?) returning id",id,uid(jwt),p.body(),p.announcement());
  }
  @GetMapping("/{id}/posts")
  List<Map<String,Object>> feed(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    require(member(jwt,id,false));
    return db.queryForList("""
       select p.id,display_name as name,body,announcement,author from core.posts p join core.users u on p.author=u.id
       where circle=? and not hidden order by announcement desc,p.created_at desc limit 100
       """,id);
  }
  @PostMapping("/{id}/posts/{post}/hide") @Transactional @ResponseStatus(NO_CONTENT)
  public void hide(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id,@PathVariable UUID post){
    require(member(jwt,id,true));
    changed(db.update("update core.posts set hidden=true where circle=? and id=? and not hidden",id,post));
    audit(jwt,"hide post in "+id,post);
  }
  @PostMapping("/affinity")
  Map<UUID,Boolean> affinity(@AuthenticationPrincipal Jwt jwt,@RequestBody @Size(max=200) List<UUID> users){
    var values=new HashMap<UUID,Boolean>();
    db.query("""
      select distinct b.user_id from core.community_memberships a join core.community_memberships b using(community_id)
      join core.communities c on c.id=a.community_id where not c.archived and a.user_id=? and a.status='ACTIVE' and b.status='ACTIVE'
      """,(org.springframework.jdbc.core.RowCallbackHandler)rs->{UUID id=rs.getObject(1,UUID.class);if(users.contains(id))values.put(id,true);},uid(jwt));
    return values;
  }
  @GetMapping("/{id}/roster")
  List<Map<String,Object>> roster(@AuthenticationPrincipal Jwt jwt,@PathVariable UUID id){
    require(member(jwt,id,false));
    return db.queryForList("select u.id,display_name as name from core.community_memberships m join core.users u on u.id=m.user_id where m.community_id=? and status='ACTIVE' limit 200",id);
  }
}