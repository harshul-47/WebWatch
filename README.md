# WebWatch
**Intelligent Website & API Monitoring Platform**

Monitor. Detect. Alert.

WebWatch aims to monitor authorized public HTTP endpoints, detect outages, track latency, and alert service owners.

## Development status
Phase 1: Spring Boot foundation and versioned PostgreSQL schema. This is not yet an operational monitoring service.

## Architecture
- Java 17 + Spring Boot, Maven
- PostgreSQL (Neon) and Flyway migrations
- Planned: React dashboard, authenticated monitor management, scheduled health checks, incidents, alert delivery and analytics.
- Planned deployment: Render free tier and a separate quota-limited scheduled execution service. Always-on operation is not guaranteed on free tiers.

## Local setup
Requirements: JDK 17+, Maven, and PostgreSQL.
Create a dedicated empty local database. Set environment variables:
```bash
export DATABASE_URL=jdbc:postgresql://localhost:5432/webwatch
export DATABASE_USERNAME=webwatch
export DATABASE_PASSWORD=your_local_password
mvn test
mvn spring-boot:run
```
Open http://localhost:8080/actuator/health. Flyway applies the schema on startup.

For a hosted database use a JDBC URL with TLS enabled. Keep actual credentials in environment variables; never commit them. The project intentionally exposes only a health endpoint at this stage.

## Roadmap
- [x] Project architecture
- [ ] Account registration and session security
- [ ] Monitor management and SSRF-safe public URL validation
- [ ] Scheduled HTTP checks, latency, outage/recovery tracking
- [ ] Dashboard and real-time updates
- [ ] Notifications, retention limits, incident analytics
- [ ] Deployment and end-to-end tests

## Security requirements
Only monitor endpoints the user is authorized to check. Disallow private, loopback, link-local, metadata and other non-public destinations, validate DNS and redirects, cap rate/size/time, and never log secrets. Enforce ownership on every monitor and incident query. 
