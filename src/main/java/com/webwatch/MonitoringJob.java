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
    private final PublicHttpProbe probe=new PublicHttpProbe();
    record Due(long id,String url,int timeout) {}
    public MonitoringJob(JdbcTemplate db,TransactionTemplate tx,@Value("${webwatch.monitoring.enabled}") boolean enabled) {
        this.db=db; this.tx=tx; this.enabled=enabled;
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
        tx.executeWithoutResult(status -> {
            var current=db.query("SELECT status FROM monitor WHERE id=? AND enabled FOR UPDATE",(rs,i)->rs.getString(1),d.id());
            if(current.isEmpty()) return;
            db.update("INSERT INTO monitor_check(monitor_id,http_status,latency_ms,outcome,error_code) VALUES(?,?,?,?,?)",
                d.id(),result.httpStatus(),result.latencyMs(),result.outcome(),result.error());
            db.update("UPDATE monitor SET status=? WHERE id=?",result.outcome(),d.id());
            if(result.outcome().equals("DOWN")) {
                db.update("INSERT INTO incident(monitor_id,reason) VALUES(?,?) ON CONFLICT (monitor_id) WHERE resolved_at IS NULL DO NOTHING",
                    d.id(),result.error()==null?"UNAVAILABLE":result.error());
            } else {
                db.update("UPDATE incident SET resolved_at=now() WHERE monitor_id=? AND resolved_at IS NULL",d.id());
            }
        });
    }
    @Scheduled(fixedDelay=3600000)
    public void retention() {
        if(enabled) db.update("DELETE FROM monitor_check WHERE checked_at<now()-interval '7 days'");
    }
}
