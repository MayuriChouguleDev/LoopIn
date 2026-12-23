package com.loopin.marketplace;

import java.util.Map;
import java.util.UUID;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.*;

@Configuration @EnableScheduling
public class Inbox {
  @org.springframework.beans.factory.annotation.Autowired ParticipantChat chat;
  private final JdbcTemplate db;
  private final ObjectMapper json;
  private final RabbitTemplate rabbit;
  static final String QUEUE="loopin.marketplace.inbox.v1";
  public Inbox(JdbcTemplate db,ObjectMapper json,RabbitTemplate rabbit){
    this.db=db; this.json=json; this.rabbit=rabbit;
  }
  @Bean Queue deadLetters(){return new Queue(QUEUE+".dead");}
  @Bean Queue inboxQueue(){
    return QueueBuilder.durable(QUEUE).deadLetterExchange("").deadLetterRoutingKey(QUEUE+".dead").build();
  }
  @Scheduled(fixedDelay=2000)
  public void dispatch() throws Exception{
    for(var row:db.queryForList("select * from marketplace_service.outbox where published_at is null order by occurred_at limit 30")){
      var envelope=Map.of("eventId",row.get("id"),"eventType",row.get("event_type"),"schemaVersion",1,
        "occurredAt",((java.sql.Timestamp)row.get("occurred_at")).toInstant().toString(),
        "correlationId",row.get("correlation_id"),"producer","marketplace-service",
        "payload",Map.of("recipient",row.get("recipient"),"requestId",row.get("request_id"),"actorId",row.get("actor_id")));
      String message=json.writeValueAsString(envelope);
      rabbit.invoke(channel->{channel.convertAndSend(QUEUE,message);channel.waitForConfirmsOrDie(5000);return null;});
      db.update("update marketplace_service.outbox set published_at=now() where id=?",row.get("id"));
    }
  }
  @RabbitListener(queues=QUEUE)
  public void consume(String message) throws Exception{
    var event=json.readTree(message);
    var payload=event.required("payload");
    String label=switch(event.required("eventType").asText()){
      case "request.accepted" -> "A neighbour accepted your request";
      case "request.completed" -> "Help confirmed · +10 points";
      default -> throw new IllegalArgumentException("Unexpected event");
    };
    db.update("""
      insert into marketplace_service.notifications(id,recipient,message)
      select ?,?,? || ': ' || title from marketplace_service.requests where id=? on conflict do nothing
      """,UUID.fromString(event.required("eventId").asText()),UUID.fromString(payload.required("recipient").asText()),
        label,UUID.fromString(payload.required("requestId").asText()));
    chat.alert(UUID.fromString(payload.required("recipient").asText()));
  }
}