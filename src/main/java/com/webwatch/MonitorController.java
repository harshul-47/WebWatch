package com.webwatch;

import java.security.Principal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/monitors")
public class MonitorController {
    private final JdbcTemplate db;
    public MonitorController(JdbcTemplate db) { this.db=db; }
    record CreateMonitor(String name,String url,Integer intervalSeconds,Boolean authorized) {}
    record ChangeState(Boolean enabled) {}
    private long owner(Principal p) { return db.queryForObject("SELECT id FROM app_user WHERE email=?",Long.class,p.getName()); }
    private void requireOwned(long id,long owner) {
        if(db.queryForObject("SELECT count(*) FROM monitor WHERE id=? AND user_id=?",Long.class,id,owner)==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Monitor not found");
    }
    @GetMapping List<Map<String,Object>> list(Principal p) {
        return db.queryForList("""
            SELECT m.id,m.name,m.target_url,m.interval_seconds,m.enabled,m.status,m.next_check_at,m.public_token,
              (SELECT cert_expires_at FROM monitor_check WHERE monitor_id=m.id ORDER BY checked_at DESC LIMIT 1) AS cert_expires_at,
              (SELECT latency_ms FROM monitor_check WHERE monitor_id=m.id ORDER BY checked_at DESC LIMIT 1) AS last_latency_ms,
              (SELECT anomaly FROM monitor_check WHERE monitor_id=m.id ORDER BY checked_at DESC LIMIT 1) AS last_anomaly,
              (SELECT checked_at FROM monitor_check WHERE monitor_id=m.id ORDER BY checked_at DESC LIMIT 1) AS last_checked_at,
              (SELECT round(100.0*count(*) FILTER(WHERE outcome!='DOWN')/nullif(count(*),0),2)
                 FROM monitor_check WHERE monitor_id=m.id AND checked_at>=now()-interval '24 hours') AS uptime_24h
            FROM monitor m WHERE user_id=? ORDER BY m.id
            """,owner(p));
    }
    @PostMapping @ResponseStatus(HttpStatus.CREATED) @Transactional
    Map<String,Long> create(Principal p,@RequestBody CreateMonitor r) {
        String name=r.name()==null?"":r.name().trim();
        int interval=r.intervalSeconds()==null?300:r.intervalSeconds();
        if(name.isBlank() || name.length()>120 || !List.of(60,300,900,1800,3600).contains(interval) || !Boolean.TRUE.equals(r.authorized()))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Name, supported interval and authorization required");
        String url;
        try { url=PublicHttpProbe.validate(r.url()).toASCIIString(); }
        catch(IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,ex.getMessage()); }
        long user=owner(p);
        db.execute("SELECT pg_advisory_xact_lock(271015)");
        if(db.queryForObject("SELECT count(*) FROM monitor WHERE user_id=?",Long.class,user)>=5 ||
           db.queryForObject("SELECT count(*) FROM monitor",Long.class)>=25)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Monitor quota reached");
        if(db.queryForObject("SELECT count(*) FROM monitor WHERE target_url=?",Long.class,url)>=2)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Endpoint already monitored");
        return Map.of("id",db.queryForObject("INSERT INTO monitor(user_id,name,target_url,interval_seconds) VALUES (?,?,?,?) RETURNING id",Long.class,user,name,url,interval));
    }
    @PatchMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void enable(Principal p,@PathVariable long id,@RequestBody ChangeState r) {
        if(r.enabled()==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        int n=db.update("UPDATE monitor SET enabled=?,next_check_at=now() WHERE id=? AND user_id=?",r.enabled(),id,owner(p));
        if(n==0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    @DeleteMapping("/{id}") @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Principal p,@PathVariable long id) {
        if(db.update("DELETE FROM monitor WHERE id=? AND user_id=?",id,owner(p))==0)
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    @GetMapping("/{id}/checks") List<Map<String,Object>> checks(Principal p,@PathVariable long id) {
        long user=owner(p);requireOwned(id,user);
        return db.queryForList("SELECT c.checked_at,c.http_status,c.latency_ms,c.outcome,c.error_code,c.anomaly,c.cert_expires_at FROM monitor_check c JOIN monitor m ON m.id=c.monitor_id WHERE m.id=? AND m.user_id=? ORDER BY c.checked_at DESC LIMIT 100",id,user);
    }
    @GetMapping("/{id}/incidents") List<Map<String,Object>> incidents(Principal p,@PathVariable long id) {
        long user=owner(p);requireOwned(id,user);
        return db.queryForList("SELECT i.opened_at,i.resolved_at,i.reason FROM incident i JOIN monitor m ON m.id=i.monitor_id WHERE m.id=? AND m.user_id=? ORDER BY i.opened_at DESC LIMIT 100",id,user);
    }
}
