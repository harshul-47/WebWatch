ALTER TABLE monitor_check ADD COLUMN cert_expires_at TIMESTAMPTZ;
ALTER TABLE monitor ADD COLUMN public_token UUID UNIQUE;
ALTER TABLE notification_log ADD COLUMN attempted_at TIMESTAMPTZ;
ALTER TABLE notification_log DROP CONSTRAINT notification_log_delivery_state_check;
ALTER TABLE notification_log ADD CONSTRAINT notification_log_delivery_state_check CHECK(delivery_state IN ('PENDING','SENDING','SENT','FAILED'));
