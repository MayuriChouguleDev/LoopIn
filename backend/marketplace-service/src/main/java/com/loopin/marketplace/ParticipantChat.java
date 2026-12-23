package com.loopin.marketplace;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.time.Instant;
import java.io.IOException;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Configuration @EnableWebSocket
public class ParticipantChat extends TextWebSocketHandler implements WebSocketConfigurer, SubProtocolCapable {
  private final JdbcTemplate db;
  private final Set<WebSocketSession> watchers=ConcurrentHashMap.newKeySet();
  void alert(UUID user){
    for(var s:watchers)if(user.toString().equals(s.getPrincipal().getName())){
      try{synchronized(s){
        if(((JwtAuthenticationToken)s.getPrincipal()).getToken().getExpiresAt().isAfter(Instant.now()))s.sendMessage(new TextMessage("inbox"));
        else s.close();
      }}catch(IOException ignored){watchers.remove(s);}
    }
  }
  private final Map<WebSocketSession,UUID> rooms=new ConcurrentHashMap<>();
  public ParticipantChat(JdbcTemplate db){this.db=db;}
  public List<String> getSubProtocols(){return List.of("loopin");}
  public void registerWebSocketHandlers(WebSocketHandlerRegistry registry){
    registry.addHandler(this,"/api/v1/requests/chat/*")
      .setAllowedOrigins("http://127.0.0.1:5173","http://localhost:5173","http://localhost:5174","http://127.0.0.1:5174");
  }
  private boolean valid(WebSocketSession socket,UUID id){
    if(!(socket.getPrincipal() instanceof JwtAuthenticationToken token) ||
      !token.getToken().getExpiresAt().isAfter(Instant.now())) return false;
    UUID user=UUID.fromString(token.getName());
    return Boolean.TRUE.equals(db.queryForObject("""
        select exists(select 1 from marketplace_service.requests where id=? and status='ACCEPTED'
        and (requester_id=? or accepted_by=?) and not exists(select from marketplace_service.blocks where (actor=requester_id and target=accepted_by) or (target=requester_id and actor=accepted_by)))
        """,Boolean.class,id,user,user));
  }
  public void afterConnectionEstablished(WebSocketSession socket) throws IOException{
    String path=socket.getUri().getPath();
    if(path.endsWith("/alerts")){watchers.add(socket);return;}
    UUID id=UUID.fromString(path.substring(path.lastIndexOf('/')+1));
    if(!valid(socket,id)){socket.close(CloseStatus.POLICY_VIOLATION);return;}
    UUID user=UUID.fromString(socket.getPrincipal().getName());
    for(var row:db.queryForList("select sender,body from (select * from marketplace_service.messages where request_id=? order by sent desc limit 100) m order by sent",id)){
      socket.sendMessage(new TextMessage((user.equals(row.get("sender"))?"You · ":"Neighbour · ")+row.get("body")));
    }
    db.update("update marketplace_service.messages set seen=true where request_id=? and sender<>?",id,user);
    rooms.put(socket,id);
    socket.sendMessage(new TextMessage("Connected · private live chat"));
  }
  protected void handleTextMessage(WebSocketSession sender,TextMessage msg) throws IOException{
    UUID id=rooms.get(sender);
    if(id==null||msg.getPayloadLength()>1000||!valid(sender,id)){sender.close(CloseStatus.POLICY_VIOLATION);return;}
    db.update("insert into marketplace_service.messages(request_id,sender,body) values(?,?,?)",id,UUID.fromString(sender.getPrincipal().getName()),msg.getPayload());
    alert(db.queryForObject("select case when requester_id=? then accepted_by else requester_id end from marketplace_service.requests where id=?",UUID.class,UUID.fromString(sender.getPrincipal().getName()),id));
    for(var entry:rooms.entrySet()){
      if(!entry.getValue().equals(id))continue;
      var peer=entry.getKey();
      if(!valid(peer,id)){peer.close(CloseStatus.POLICY_VIOLATION);continue;}
      if(peer!=sender)db.update("update marketplace_service.messages set seen=true where request_id=? and sender=?",id,UUID.fromString(sender.getPrincipal().getName()));
      synchronized(peer){
        if(peer.isOpen())peer.sendMessage(new TextMessage((peer==sender?"You · ":"Neighbour · ")+msg.getPayload()));
      }
    }
  }
  public void afterConnectionClosed(WebSocketSession socket,CloseStatus status){watchers.remove(socket);rooms.remove(socket);}
}