# Kanso server - context

Spring Boot REST API for the Kanso delivery management platform. Read this before changing the backend.

## Stack
Java 21, Spring Boot 3.5, Spring Web, Spring Data JPA (Hibernate), Spring Security with stateless JWT (jjwt 0.12),
Bean Validation, Lombok, H2 (default, file based) or PostgreSQL (`postgres` profile), JUnit 5 + MockMvc.

## Run, test, build
```bash
mvn spring-boot:run                              # http://localhost:8080, H2 file DB in ./data
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
mvn test                                         # 6 integration tests (in-memory H2)
mvn package                                      # runnable jar in target/
```
Use JDK 21 (`JAVA_HOME`). A different default JDK on PATH will fail the build.

## Package layout (`com.kanso`)
| Package | Contents |
| --- | --- |
| `config` | `KansoProperties` (typed `kanso.*` config), `DataSeeder` (demo data, only when `kanso.seed.enabled=true` and DB is empty) |
| `domain` | JPA entities and enums. `Jira` holds the core fields plus the BA, developer and tester sections |
| `repository` | Spring Data repositories; grouped-count queries return `Object[]{jiraId, count}` rows |
| `dto` | `Requests` (inbound, validated records), `Views` (small outbound records), `JiraDto`, `DashboardDtos` |
| `security` | `SecurityConfig`, `JwtService`, `JwtAuthFilter`, `CurrentUser`, `AuthUser` principal |
| `service` | Business logic: `JiraService`, `JiraItemService`, `DashboardService`, `EscalationService`, `NotificationService`, `AuditService`, `ReportService`, `StorageService`, `UserService`, `JiraAccess` |
| `web` | Controllers, `ApiException`, `GlobalExceptionHandler` |

## API (all under `/api`, JWT bearer token except login)
| Area | Endpoints |
| --- | --- |
| Auth | `POST /auth/login`, `GET /auth/me` |
| Users / projects | `GET/POST /users`, `PUT /users/{id}`, `GET/POST /projects` (writes admin only) |
| Jira | `GET /jiras?month&phase&projectId&q&mine`, `GET/POST /jiras`, `PUT /jiras/{id}`, `PUT /jiras/{id}/assignment` |
| Sections | `PUT /jiras/{id}/design`, `/development`, `/testing` |
| Workflow | `POST /jiras/{id}/transition` body `{targetPhase}` |
| Items | `GET/POST /jiras/{id}/open-points`, `POST .../open-points/{pid}/resolve`, same for `/blockers` |
| Documents | `GET/POST /jiras/{id}/documents` (multipart: `docType`, `file` or `link`, optional `name`), `GET /documents/{id}/download` |
| Time / history | `GET/POST /jiras/{id}/time`, `GET /jiras/{id}/audit` |
| Month | `GET /months`, `POST /months/carry-forward` `{fromMonth,toMonth}` (admin) |
| Dashboards | `GET /dashboard/project`, `/business-analysts`, `/developers`, `/testers` (optional `?month=yyyy-MM`) |
| Other | `GET /reports/jiras.csv`, notifications (`/notifications`, `/unread-count`, `/{id}/read`, `/read-all`), `GET /audit` (admin), `POST /admin/escalations/run` (admin) |

Errors use `{status, message, timestamp, fieldErrors}`. 401 = no/invalid token, 403 = role or assignment rule.

## Rules and invariants
- **Authorisation has two layers.** `@PreAuthorize` on controllers gates by role; `JiraAccess.requireAssigned` further
  requires non-admins to be the *assigned* BA/developer/tester for section edits and time logging. Keep both.
- **Workflow transitions** live in `JiraService.transition`. Non-admins: exactly one phase forward, only from a phase they
  own (Design=BA, Development=Developer, Testing/UAT=Tester). Guards: FSD + no open points to leave Design; no open
  blockers to leave Development. Admin may jump or go backwards; moving back to Development or earlier from a later
  phase increments `reopenCount`.
- **Every Jira mutation must write an `AuditService.record(...)`** (who, action, field, old, new). `JiraService.apply`
  does this for field updates; `null` in a request means "no change".
- **Month** is a `yyyy-MM` string. Carry-forward moves non-done Jira (not DEPLOYED/CLOSED), increments
  `carryForwardCount`, and keeps `createdMonth` for trend reporting.
- **Dashboards** are computed in memory from `JiraRepository` results (fine for team-scale data); "done" = DEPLOYED or CLOSED,
  "blocked" = has an open blocker, "overdue" = past due date and not done.
- **Notifications** are always saved in-app; Teams webhook and e-mail delivery are best effort and never fail the request.
- **File uploads** are stored under `kanso.storage.dir/<jiraKey>/<uuid>-<sanitised name>`; paths are checked to stay
  inside the storage root. Downloads are sent as `attachment` with `nosniff`.
- **CSV export** quotes all cells and prefixes `'` to cells starting with `= + - @` (formula injection).
- Entities use `open-in-view=false`; map to DTOs inside `@Transactional` services.

## Configuration (`application.yml`, override with env vars)
| Property | Env var | Default |
| --- | --- | --- |
| `kanso.jwt.secret` | `KANSO_JWT_SECRET` | dev-only value, must be 32+ chars in real use |
| `kanso.jwt.expiration-minutes` | | 480 |
| `kanso.cors.allowed-origins` | | `http://localhost:5173` |
| `kanso.storage.dir` | | `./uploads` |
| `kanso.escalation.open-point-days` / `deadline-warning-days` | | 5 / 2 |
| `kanso.notifications.teams-webhook-url` | `KANSO_TEAMS_WEBHOOK` | empty (disabled) |
| `kanso.notifications.email-from` | `KANSO_MAIL_FROM` | empty (disabled); also set `spring.mail.*` |
| `kanso.seed.enabled` | | `true` - disable outside demos |
| PostgreSQL profile | `KANSO_DB_URL`, `KANSO_DB_USER`, `KANSO_DB_PASSWORD` | `localhost:5432/kanso` |

## Known limitations
- Schema is managed by `spring.jpa.hibernate.ddl-auto=update`; add Flyway/Liquibase before production.
- Column names avoid reserved words (`work_month`, `jira_key`, `is_read`, ...) so the same mapping works on H2 and PostgreSQL.
- No refresh tokens or password reset; tokens expire after `expiration-minutes`.
- PDF export, Jira synchronisation and AI features are roadmap items.
