package com.webwatch;

import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class StatusController {
    private final JdbcTemplate db;
    private final AlertDelivery alerts;
    public StatusController(JdbcTemplate db,AlertDelivery alerts){this.db=db;this.alerts=alerts;}
    record Publish(Boolean published){}
    @PatchMapping("/monitors/{id}/publication") Map<String,Object> publish(Principal p,@PathVariable long id,@RequestBody Publish body){
        if(body.published()==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        UUID token=body.published()?UUID.randomUUID():null;
        int updated=db.update("UPDATE monitor SET public_token=? WHERE id=? AND user_id=(SELECT id FROM app_user WHERE email=?)",token,id,p.getName());
        if(updated==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return body.published()?Map.of("published",true,"token",token):Map.of("published",false);
    }
    @GetMapping("/public/status/{token}") ResponseEntity<Map<String,Object>> status(@PathVariable UUID token){
        var rows=db.queryForList("""
            SELECT m.name,CASE WHEN m.enabled THEN m.status ELSE 'PAUSED' END AS status,
            (SELECT max(checked_at) FROM monitor_check WHERE monitor_id=m.id) AS last_checked_at,
            (SELECT round(100.0*count(*) FILTER(WHERE outcome!='DOWN')/nullif(count(*),0),2)
                FROM monitor_check WHERE monitor_id=m.id AND checked_at>=now()-interval '24 hours') AS uptime_24h
            FROM monitor m WHERE public_token=?
            """,token);
        if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(rows.get(0));
    }
    @GetMapping("/alerts") Map<String,Object> alertStatus(Principal p){
        boolean owner=alerts.isOwner(p.getName());
        var rows=db.queryForList("""
            SELECT n.event_type,n.channel,n.delivery_state,n.created_at,n.attempted_at,m.name
            FROM notification_log n JOIN incident i ON i.id=n.incident_id JOIN monitor m ON m.id=i.monitor_id
            JOIN app_user u ON u.id=m.user_id WHERE u.email=? ORDER BY n.id DESC LIMIT 20
            """,p.getName());
        return Map.of("emailEnabled",owner&&alerts.emailReady(),"discordEnabled",owner&&alerts.discordReady(),"deliveries",rows);
    }
    @GetMapping("/monitors/{id}/analytics") Map<String,Object> analytics(Principal p,@PathVariable long id){
        Long count=db.queryForObject("SELECT count(*) FROM monitor m JOIN app_user u ON u.id=m.user_id WHERE m.id=? AND u.email=?",Long.class,id,p.getName());
        if(count==null||count==0)throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return db.queryForMap("""
            SELECT count(*) AS checks,count(*) FILTER(WHERE c.outcome='DOWN') AS failures,
            count(*) FILTER(WHERE c.anomaly) AS anomalies,
            round(avg(c.latency_ms)) AS avg_ms,
            round(percentile_cont(0.95) WITHIN GROUP(ORDER BY c.latency_ms)::numeric) AS p95_ms
            FROM monitor_check c JOIN monitor m ON m.id=c.monitor_id JOIN app_user u ON u.id=m.user_id
            WHERE m.id=? AND u.email=? AND c.checked_at>=now()-interval '7 days'
            """,id,p.getName());
    }
}
