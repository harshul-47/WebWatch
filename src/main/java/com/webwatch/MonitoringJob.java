package com.webwatch;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
public class MonitoringJob {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final boolean enabled;
    private final MonitorEvents events;
    private final AlertDelivery alerts;
    private final PublicHttpProbe probe=new PublicHttpProbe();
    record Due(long id,String url,int timeout) {}
    public MonitoringJob(JdbcTemplate db,TransactionTemplate tx,@Value("${webwatch.monitoring.enabled}") boolean enabled,MonitorEvents events,AlertDelivery alerts) {
        this.db=db; this.tx=tx; this.enabled=enabled; this.events=events; this.alerts=alerts;
    }
    @Scheduled(fixedDelay=5000)
    public void run() {
        if(!enabled) return;
        List<Due> due=tx.execute(status -> db.query("""
            WITH selected AS (SELECT id FROM monitor WHERE enabled AND next_check_at<=now()
                ORDER BY next_check_at LIMIT 1 FOR UPDATE SKIP LOCKED)
            UPDATE monitor m SET next_check_at=now()+make_interval(secs=>m.interval_seconds)
            FROM selected s WHERE m.id=s.id RETURNING m.id,m.target_url,m.timeout_ms
            """,(rs,i)->new Due(rs.getLong(1),rs.getString(2),rs.getInt(3))));
        if(due==null || due.isEmpty()) return;
        Due d=due.get(0);
        var result=probe.check(d.url(),d.timeout());
        String email=tx.execute(status -> {
            var current=db.query("SELECT u.email FROM monitor m JOIN app_user u ON u.id=m.user_id WHERE m.id=? AND m.enabled FOR UPDATE OF m",(rs,i)->rs.getString(1),d.id());
            if(current.isEmpty()) return null;
            boolean anomaly=!result.outcome().equals("DOWN") && Boolean.TRUE.equals(db.queryForObject("""
              SELECT count(*),coalesce(avg(latency_ms),0),coalesce(stddev_pop(latency_ms),0)
              FROM (SELECT latency_ms FROM monitor_check WHERE monitor_id=? AND outcome!='DOWN'
                AND latency_ms IS NOT NULL ORDER BY checked_at DESC LIMIT 30) recent
              """,(rs,i)->LatencyAnomaly.isAnomaly(rs.getLong(1),rs.getDouble(2),rs.getDouble(3),result.latencyMs()),d.id()));
            db.update("INSERT INTO monitor_check(monitor_id,http_status,latency_ms,outcome,error_code,anomaly,cert_expires_at) VALUES(?,?,?,?,?,?,?)",
                d.id(),result.httpStatus(),result.latencyMs(),result.outcome(),result.error(),anomaly,result.certExpiresAt()==null?null:java.sql.Timestamp.from(result.certExpiresAt()));
            db.update("UPDATE monitor SET status=? WHERE id=?",result.outcome(),d.id());
            if(result.outcome().equals("DOWN")) {
                var opened=db.query("INSERT INTO incident(monitor_id,reason) VALUES(?,?) ON CONFLICT (monitor_id) WHERE resolved_at IS NULL DO NOTHING RETURNING id",
                    (rs,i)->rs.getLong(1),d.id(),result.error()==null?"UNAVAILABLE":result.error());
                for(long id:opened)alerts.enqueue(id,current.get(0),"OUTAGE");
            } else {
                var resolved=db.query("UPDATE incident SET resolved_at=now() WHERE monitor_id=? AND resolved_at IS NULL RETURNING id",(rs,i)->rs.getLong(1),d.id());
                for(long id:resolved)alerts.enqueue(id,current.get(0),"RECOVERY");
            }
            return current.get(0);
        });
        if(email!=null)events.changed(email);
    }
    @Scheduled(fixedDelay=3600000)
    public void retention() {
        if(enabled) db.update("DELETE FROM monitor_check WHERE checked_at<now()-interval '7 days'");
    }
}
