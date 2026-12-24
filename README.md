# WebWatch

**Website & API monitoring with automated incident detection and email alerts.**

[Live application](https://webwatch-uzie.onrender.com) · [Source code](https://github.com/harshul-47/WebWatch)

WebWatch helps developers monitor their web applications and public HTTP APIs from a single dashboard. It periodically checks endpoints, records availability and response latency, detects outages and unusual performance, and tracks recovery. The live MVP runs on Render with a Neon PostgreSQL database.

## Features

- **Uptime monitoring:** scheduled HTTP(S) checks with configurable intervals, response codes, latency and operational/degraded/down status.
- **Incident management:** record service failures and recovery in incident history.
- **Email notifications:** Resend-powered outage and recovery notifications for the configured operator.
- **Real-time dashboard:** React visualizations with account-scoped WebSocket refresh signals and polling fallback.
- **Analytics:** observed uptime and response-time history over seven days.
- **Latency anomaly detection:** flag unusual response times using a rolling statistical baseline.
- **TLS certificate monitoring:** track certificate expiration on verified HTTPS connections.
- **Public status pages:** opt-in shareable monitor status links.
- **Account isolation:** session authentication, BCrypt password hashing, CSRF protection and account-scoped monitor access.

## Live dashboard screenshots

**Service overview — live monitoring of TransitIQ and simulated failures**

![WebWatch service overview](docs/screenshots/dashboard.webp)

**Monitor analytics — response-time history, TLS expiry and service status**

![WebWatch monitor details](docs/screenshots/monitor-details.webp)

**Incident recovery — a test endpoint becomes reachable; the recovery notification is queued**

![WebWatch notification history](docs/screenshots/notifications.webp)

## Architecture

```mermaid
flowchart LR
    U["User browser"] -->|"HTTPS / REST"| A["Spring Boot API"]
    A -->|"WebSocket updates"| U
    A <--> D[("Neon PostgreSQL")]
    S["Scheduled monitoring jobs"] -->|"Validated HTTP(S) probes"| T["Monitored website / API"]
    T -->|"Status, latency and TLS"| S
    S -->|"Checks and incidents"| D
    S -->|"Incident events"| A
    S -->|"Operator notifications"| R["Resend Email API"]
    R --> E["Operator inbox"]
```

The React frontend is built into the Spring Boot Docker image. The API, scheduler and WebSocket server run within the same Render web service; dedicated data storage lives in Neon.

## Technology stack

| Layer | Technology |
| --- | --- |
| Frontend | React, Node.js 22 (build) |
| Backend | Java 17, Spring Boot, Spring Security |
| Scheduled monitoring | Spring scheduling, HTTP(S) probes |
| Realtime updates | WebSockets, polling fallback |
| Persistence | PostgreSQL (Neon), Flyway migrations |
| Notifications | Resend Email API |
| Deployment / CI | Docker, Render, GitHub Actions |

## Try the live demo

1. Open the [WebWatch dashboard](https://webwatch-uzie.onrender.com) and create an account.
2. Register an endpoint you own or have permission to monitor.
3. Choose a check interval and observe status, latency, uptime and incident history.
4. For a controlled demonstration, use HTTPBin test endpoints: `https://httpbin.org/status/200` for a reachable endpoint or `https://httpbin.org/status/503` for a failure.
5. To exercise recovery, briefly monitor `https://httpbin.org/status/200,503`. It returns varying status codes; wait for a failure followed by a successful check, then pause the test monitor.

Email delivery is configured for the project operator, not arbitrary registered users. The live instance has been tested with a reachable website, a simulated failure and an outage email. The operator also confirmed receipt of a recovery email after the test endpoint became reachable.

## Run locally

Requirements: Java 17+, Maven, PostgreSQL, and Node.js 22+ for the React frontend. Create a dedicated empty database and user, then set:

```bash
export DATABASE_URL=jdbc:postgresql://localhost:5432/webwatch
export DATABASE_USERNAME=webwatch
export DATABASE_PASSWORD=your_local_password
cd frontend && npm install && npm run build && cd ..
cp -r frontend/dist/. src/main/resources/static/
mvn test
mvn spring-boot:run
```

Open http://localhost:8080. Flyway creates the tables. For hosted PostgreSQL use TLS; set `SESSION_SECURE=true` behind HTTPS. `MONITORING_ENABLED=false` disables the scheduled checker.

Alternatively, build using the repository Dockerfile. The Docker build uses Google's documented Maven Central mirror to avoid previously observed rate limits.

### Optional email configuration

Set the following environment variables in the deployment environment, never in source control:

| Variable | Purpose |
| --- | --- |
| `ALERT_OWNER_EMAIL` | Authorized operator's registered WebWatch email |
| `RESEND_API_KEY` | Resend sending-access API key |
| `ALERT_EMAIL_FROM` | Authorized sender email |

External notifications are disabled when configuration is absent. A verified sender domain enables broader recipient eligibility in Resend; this prototype still sends only to the configured operator. Resend's test sender `onboarding@resend.dev` is limited to the Resend account's own email. Secure the operator's WebWatch account before enabling delivery. Alert attempts are capped at 10 per 24 hours, with a delivery log and no automatic resend after uncertainty. Optional Discord delivery is implemented but not configured for this deployment.

## API overview

| Method | Route | Purpose |
| --- | --- | --- |
| GET | `/api/csrf` | Acquire CSRF token (refresh after authentication) |
| POST | `/api/register` | Register with JSON email and password |
| POST | `/api/login` | Sign in with form-encoded username/password |
| POST | `/api/logout` | Sign out |
| GET | `/api/me` | Current user |
| GET / POST | `/api/monitors` | List or create monitors |
| PATCH / DELETE | `/api/monitors/{id}` | Pause/resume or delete |
| GET | `/api/monitors/{id}/checks` | Check history |
| GET | `/api/monitors/{id}/incidents` | Incident history |
| GET | `/actuator/health` | App health |

## Detection logic and limits

- Up to 5 monitors per account and 25 globally. Check intervals are 60–3600 seconds; checks run serially.
- Only monitor authorized endpoints. HTTP(S) public IPv4 only, standard ports, no credentials, query strings, fragments or redirects. Requests connect to a validated resolved IPv4 address. TLS verifies hostname; no response body is retained.
- HTTP 2xx/3xx is reachable; reachable responses over 1000 ms are degraded; other statuses and connection failures are down. Redirect destinations are not checked.
- Observed availability is the proportion of reachable recorded checks, not a guarantee of availability during scheduler downtime.
- Latency anomalies use the previous 30 reachable checks (minimum 10), flagging a response exceeding both 1.5× the mean and the mean plus max(150 ms, 3 standard deviations). This is statistical detection, not trained machine learning.
- Check history is retained for seven days; incidents are retained until monitor deletion.
- Login throttling is local to the process; account email verification is not yet implemented.
- Public status links disclose only the owner-selected monitor name, latest status, last check and observed uptime. Owners can unpublish; republishing generates a fresh link.
- TLS dates are captured on verified HTTPS connections. An expired or invalid certificate may appear as a TLS failure instead of an expiry date.
- Render's free web service can sleep when idle; continuous 24/7 monitoring is not guaranteed. Neon has independent free-tier quotas.
- This is a portfolio MVP, not a production-hardened monitoring service.

## Verification and project status

- [x] Java/PostgreSQL build and account-isolation integration tests
- [x] React dashboard and WebSocket refresh implementation
- [x] Statistical anomaly detection, TLS checks, analytics and opt-in public status pages
- [x] Render deployment and Neon database migrations
- [x] Live reachable-site and failure checks
- [x] Live outage email received by operator
- [x] Live recovery email received by operator
- [x] Dashboard screenshots

GitHub Actions Java CI passed for the deployed application commit.

## Author

Harshul Samant Rai · [GitHub](https://github.com/harshul-47)
