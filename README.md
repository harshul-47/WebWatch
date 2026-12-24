# WebWatch
**Intelligent Website & API Monitoring Platform**

Monitor. Detect. Alert.

## Development status
Phase 4 adds opt-in shareable status pages, TLS certificate expiry and seven-day check analytics. Optional operator-only email and Discord outage/recovery delivery is implemented but disabled until configured. Phase 3 adds a React dashboard with response-time graphs, account-scoped WebSocket refresh signals (polling fallback), and statistical latency anomaly detection. The original lightweight interface remains as a fallback when the frontend has not been built. No deployment or guaranteed 24/7 scheduling yet.

## Run locally
Java 17+, Maven, PostgreSQL, Node.js 22+ for the React frontend. Create a dedicated empty database and user, then set:
```bash
export DATABASE_URL=jdbc:postgresql://localhost:5432/webwatch
export DATABASE_USERNAME=webwatch
export DATABASE_PASSWORD=your_local_password
cd frontend && npm install && npm run build && cd ..
cp -r frontend/dist/. src/main/resources/static/
mvn test
mvn spring-boot:run
```
Open http://localhost:8080. Flyway creates the tables. For hosted PostgreSQL use TLS; set SESSION_SECURE=true behind HTTPS. Never commit actual credentials. MONITORING_ENABLED=false disables the scheduled checker.

## Scope and limits
- At most 5 monitors/account and 25 globally; 60–3600 second intervals, processed serially.
- Only monitor endpoints you are authorized to check. HTTP(S) public IPv4 only, standard ports, no credentials, query strings, fragments or redirects. Requests connect to a validated resolved IPv4 address. TLS verifies the hostname. No response body retained.
- 2xx/3xx are reachable; over 1000 ms is degraded; other status codes or connection failures are down. Redirect destinations are not checked.
- Availability is the proportion of recorded reachable checks, not a measurement of gaps when the scheduler is offline.
- Response check history retained for 7 days; incident history retained until monitor deletion.
- Login sessions, BCrypt and CSRF validation are implemented. Authentication attempt throttling is local to the application process; no email verification yet.
- For public deployment, review outbound network policy, rate-limits, DNS and TLS timeouts, credential handling, quotas and concurrency. This prototype is not production-hardened.

Anomaly detection uses the previous 30 reachable checks (at least 10), flagging a response above both 1.5× the mean and the mean plus max(150ms, 3 standard deviations). This is statistical detection, not a trained ML model.

## Roadmap
- [x] Spring Boot / PostgreSQL / Docker foundation
- [x] Account and session APIs, monitor management, HTTP checker and incidents (implementation)
- [x] Basic live-polling dashboard (implementation)
- [x] Build + account isolation integration tests against PostgreSQL
- [x] React UI and WebSocket refresh signals (implementation)
- [x] Statistical latency anomalies (implementation)
- [x] Email/Discord delivery integration (configuration required)
- [x] SSL certificate expiry, opt-in public status pages and seven-day analytics
- [ ] Free-tier deployment and independent scheduled monitoring

## Optional alerts
External notifications are disabled by default. Configure the authorized operator's email via ALERT_OWNER_EMAIL, RESEND_API_KEY and ALERT_EMAIL_FROM for Resend, and/or DISCORD_WEBHOOK_URL for Discord. Use a verified sender and authorized recipient only; this demo does not accept arbitrary browser-provided recipients or webhooks. The operator account must be secured before enabling delivery. Alerts are capped at 10 attempts per 24 hours, with a delivery log and no automatic resend after uncertainty. Never commit keys or webhook tokens.

Public status links disclose only the owner-selected monitor name, latest status, last check and observed uptime. The owner may unpublish; republishing generates a fresh link. TLS dates are captured on verified HTTPS connections; expired or otherwise invalid certificates may appear as a TLS failure instead of an expiry date.

## API
GET /api/csrf — acquire CSRF token (refresh after authentication).
POST /api/register — JSON email and password.
POST /api/login — form-encoded username/password.
POST /api/logout — sign out.
GET /api/me — current user.
GET/POST /api/monitors — list/create.
PATCH/DELETE /api/monitors/{id} — pause/resume/delete.
GET /api/monitors/{id}/checks and /incidents — owned monitor history.
GET /actuator/health — service health.
