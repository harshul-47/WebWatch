package com.webwatch;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Opt-in operator integration: no arbitrary recipient or webhook accepted from a browser. */
@Component
public class AlertDelivery {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final ObjectMapper json;
    private final String owner,apiKey,from,webhook;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();
    public AlertDelivery(JdbcTemplate db,TransactionTemplate tx,ObjectMapper json,
        @Value("${webwatch.alerts.owner}") String owner,@Value("${webwatch.alerts.resend-key}") String apiKey,
        @Value("${webwatch.alerts.email-from}") String from,@Value("${webwatch.alerts.discord-webhook}") String webhook){
        this.db=db;this.tx=tx;this.json=json;this.owner=owner.strip().toLowerCase(Locale.ROOT);this.apiKey=apiKey;this.from=from;this.webhook=webhook;
    }
    boolean emailReady(){return !owner.isBlank()&&!apiKey.isBlank()&&!from.isBlank();}
    boolean discordReady(){return !owner.isBlank()&&validWebhook(webhook);}
    static boolean validWebhook(String url){return url!=null&&url.matches("https://discord\\.com/api/webhooks/[0-9]{15,25}/[A-Za-z0-9_-]{20,150}");}
    boolean isOwner(String email){return !owner.isBlank()&&owner.equalsIgnoreCase(email);}
    void enqueue(long incident,String email,String event){
        if(!isOwner(email))return;
        if(emailReady())insert(incident,event,"EMAIL");
        if(discordReady())insert(incident,event,"DISCORD");
    }
    private void insert(long incident,String event,String channel){
        db.update("INSERT INTO notification_log(incident_id,event_type,channel) VALUES(?,?,?) ON CONFLICT DO NOTHING",incident,event,channel);
    }
    record Task(long id,String event,String channel,String name){}
    @Scheduled(fixedDelay=30000)
    public void dispatch(){
        if(!emailReady()&&!discordReady())return;
        var tasks=tx.execute(s->{
            db.update("UPDATE notification_log SET delivery_state='FAILED' WHERE delivery_state='SENDING' AND attempted_at<now()-interval '5 minutes'");
            Long attempts=db.queryForObject("SELECT count(*) FROM notification_log WHERE attempted_at>=now()-interval '24 hours'",Long.class);
            if(attempts==null||attempts>=10)return List.<Task>of();
            var rows=db.query("""
                SELECT n.id,n.event_type,n.channel,m.name
                FROM notification_log n JOIN incident i ON i.id=n.incident_id JOIN monitor m ON m.id=i.monitor_id
                JOIN app_user u ON u.id=m.user_id
                WHERE n.delivery_state='PENDING' AND lower(u.email)=? ORDER BY n.id LIMIT 1 FOR UPDATE OF n SKIP LOCKED
                """,(rs,i)->new Task(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4)),owner);
            if(!rows.isEmpty())db.update("UPDATE notification_log SET delivery_state='SENDING',attempted_at=now() WHERE id=?",rows.get(0).id());
            return rows;
        });
        if(tasks==null||tasks.isEmpty())return;
        Task t=tasks.get(0);boolean success=false;
        try{
            String message="WebWatch: "+t.name()+" — "+(t.event().equals("OUTAGE")?"Service down":"Service recovered");
            HttpRequest.Builder request;
            if(t.channel().equals("EMAIL")&&emailReady()){
                request=HttpRequest.newBuilder(URI.create("https://api.resend.com/emails"))
                    .header("Authorization","Bearer "+apiKey).header("Idempotency-Key","webwatch-"+t.id())
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("from",from,"to",List.of(owner),"subject","WebWatch "+t.event(),"text",message))));
            }else if(t.channel().equals("DISCORD")&&discordReady()){
                request=HttpRequest.newBuilder(URI.create(webhook))
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("content",message,"allowed_mentions",Map.of("parse",List.of())))));
            }else throw new IllegalStateException("Channel not configured");
            int code=http.send(request.timeout(Duration.ofSeconds(10)).header("Content-Type","application/json").build(),HttpResponse.BodyHandlers.discarding()).statusCode();
            success=code>=200&&code<300;
        }catch(Exception ignored){/* no secret-bearing URLs, headers, or exceptions in logs */}
        db.update("UPDATE notification_log SET delivery_state=? WHERE id=?",success?"SENT":"FAILED",t.id());
    }
}
