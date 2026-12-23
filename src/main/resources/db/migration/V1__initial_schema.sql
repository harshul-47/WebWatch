CREATE TABLE app_user (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 email VARCHAR(254) NOT NULL,
 password_hash VARCHAR(255) NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX user_email_ci ON app_user (lower(email));

CREATE TABLE monitor (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 user_id BIGINT NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
 name VARCHAR(120) NOT NULL,
 target_url VARCHAR(2048) NOT NULL,
 enabled BOOLEAN NOT NULL DEFAULT TRUE,
 interval_seconds INTEGER NOT NULL DEFAULT 300 CHECK (interval_seconds BETWEEN 60 AND 3600),
 timeout_ms INTEGER NOT NULL DEFAULT 5000 CHECK (timeout_ms BETWEEN 500 AND 15000),
 status VARCHAR(12) NOT NULL DEFAULT 'UNKNOWN' CHECK (status IN ('UNKNOWN','UP','DEGRADED','DOWN')),
 next_check_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX monitor_owner ON monitor(user_id);
CREATE INDEX monitor_due ON monitor(next_check_at) WHERE enabled;

CREATE TABLE monitor_check (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 monitor_id BIGINT NOT NULL REFERENCES monitor(id) ON DELETE CASCADE,
 checked_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 http_status SMALLINT CHECK (http_status BETWEEN 100 AND 599),
 latency_ms INTEGER CHECK (latency_ms >= 0),
 outcome VARCHAR(12) NOT NULL CHECK (outcome IN ('UP','DEGRADED','DOWN')),
 error_code VARCHAR(100)
);
CREATE INDEX monitor_check_history ON monitor_check(monitor_id, checked_at DESC);

CREATE TABLE incident (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 monitor_id BIGINT NOT NULL REFERENCES monitor(id) ON DELETE CASCADE,
 opened_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 resolved_at TIMESTAMPTZ CHECK (resolved_at >= opened_at),
 reason VARCHAR(255) NOT NULL
);
CREATE UNIQUE INDEX incident_single_active ON incident(monitor_id) WHERE resolved_at IS NULL;

CREATE TABLE notification_log (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 incident_id BIGINT NOT NULL REFERENCES incident(id) ON DELETE CASCADE,
 event_type VARCHAR(16) NOT NULL CHECK (event_type IN ('OUTAGE','RECOVERY')),
 channel VARCHAR(16) NOT NULL CHECK (channel IN ('EMAIL','DISCORD')),
 delivery_state VARCHAR(16) NOT NULL DEFAULT 'PENDING' CHECK (delivery_state IN ('PENDING','SENT','FAILED')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 UNIQUE (incident_id,event_type,channel)
);
