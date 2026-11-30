# Kanso server - context

Spring Boot REST API for the Kanso delivery management platform. Read this before changing the backend.

## Stack
Java 21, Spring Boot 3.5, Spring Web, Spring Data JPA (Hibernate), Spring Security with stateless JWT (jjwt 0.12),
Bean Validation, Lombok, Apache POI (xlsx) and commons-csv (import), H2 (default, file based) or PostgreSQL
(`postgres` profile), JUnit 5 + MockMvc.

## Run, test, build
```bash
mvn spring-boot:run                              # http://localhost:8080, H2 file DB in ./data
mvn spring-boot:run -Dspring-boot.run.profiles=postgres
mvn test                                         # integration tests, each class on its own in-memory H2
mvn package                                      # runnable jar in target/
```
Use JDK 21 (`JAVA_HOME`). A different default JDK on PATH will fail the build.
The seeder only runs on an empty database: delete `./data` to get new demo data after an upgrade.

## Package layout (`com.kanso`)
| Package | Contents |
| --- | --- |
| `config` | `KansoProperties` (typed `kanso.*` config), `DataSeeder` (demo users, Jira, updates and history; only when `kanso.seed.enabled=true` and the DB is empty) |
| `domain` | JPA entities and enums. `Jira` holds the core fields plus the BA, developer and tester sections, `progressPercent` and `businessValidationStatus` |
| `repository` | Spring Data repositories; grouped-count queries return `Object[]{jiraId, count}` rows |
| `dto` | `Requests` (inbound, validated records), `Views` (outbound records incl. `WorklogView`, `TimelineItem`), `JiraDto`, `DashboardDtos`, `ReportDtos`, `ImportDtos` |
| `security` | `SecurityConfig`, `JwtService`, `JwtAuthFilter`, `CurrentUser`, `AuthUser` principal |
| `service` | `JiraService`, `JiraItemService`, `WorklogService`, `ReportingService`, `DashboardService`, `EscalationService`, `NotificationService`, `AuditService`, `ReportService` (CSV), `StorageService`, `UserService`, `JiraAccess` |
| `service.importer` | `ImportService` (scan tables, validate, create/update), `TabularReader` (CSV + every XLSX sheet), `ImportMapping` (header and value synonyms), `TrackerRules` (release-tracker rules: stages, keys, people, comment log, dates) |
| `web` | Controllers, `ApiException`, `GlobalExceptionHandler` |

## API (all under `/api`, JWT bearer token except where noted)
| Area | Endpoints |
| --- | --- |
| Auth | `POST /auth/login`, `POST /auth/register` *(public)*, `GET /auth/options` *(public)*, `GET /auth/me` |
| Users / projects | `GET /users` (`?includeInactive=true` is honoured for admins only), `GET /users/counts`, `POST /users`, `PUT /users/{id}` `{name?, role?, status?, password?}`, `DELETE /users/{id}` (rejects a pending registration), `GET/POST /projects` (writes admin only) |
| Jira | `GET /jiras?month&phase&projectId&q&mine`, `GET/POST /jiras`, `PUT /jiras/{id}`, `PUT /jiras/{id}/assignment` |
| Sections | `PUT /jiras/{id}/design`, `/development`, `/testing` |
| Workflow | `POST /jiras/{id}/transition` body `{targetPhase}` |
| Worklog | `GET/POST /jiras/{id}/worklogs`, `GET /jiras/{id}/timeline`, `PUT /worklogs/{id}` (text only), `DELETE /worklogs/{id}` (admin), `GET /worklogs/recent?limit` |
| Items | `GET/POST /jiras/{id}/open-points`, `POST .../open-points/{pid}/resolve`, same for `/blockers` |
| Documents | `GET/POST /jiras/{id}/documents` (multipart: `docType`, `file` or `link`, optional `name`), `GET /documents/{id}/download` |
| Time / history | `GET/POST /jiras/{id}/time`, `GET /jiras/{id}/audit` |
| Import (admin) | `POST /imports/jira` multipart `file` + `projectId?`, `month?`, `dryRun`; `GET /imports/jira/template.csv` |
| Reports | `GET /reports/daily?date`, `/reports/weekly?date` (any day of the week), `/reports/monthly?month=yyyy-MM`, `GET /reports/jiras.csv` |
| Month | `GET /months`, `POST /months/carry-forward` `{fromMonth,toMonth}` (admin) |
| Dashboards | `GET /dashboard/project`, `/business-analysts`, `/developers`, `/testers` (optional `?month=yyyy-MM`) |
| Other | notifications (`/notifications`, `/unread-count`, `/{id}/read`, `/read-all`), `GET /audit` (admin), `POST /admin/escalations/run` (admin) |

Errors use `{status, message, timestamp, fieldErrors}`. 401 = no/invalid token, 403 = role or assignment rule, 400 = malformed or invalid input.

## Rules and invariants
- **Authorisation has two layers.** `@PreAuthorize` on controllers gates by role; `JiraAccess.requireAssigned` further
  requires non-admins to be the *assigned* BA/developer/tester for section edits and time logging. Keep both.
- **Accounts.** `User.active` (switched off by an admin) and `User.approved` (false for self-registered users until approved)
  are separate flags; `canSignIn()` needs both and `status()` derives PENDING / ACTIVE / INACTIVE. Self-registration always creates
  a `VIEWER`; the role in the request body is not read. Login checks the password first (`AuthenticationManager`) and only then reports
  "awaiting approval" or "deactivated", so account state is not revealed to anyone guessing e-mails. `JwtAuthFilter` re-checks
  `canSignIn()` on every request, so deactivation takes effect immediately. Admins cannot deactivate themselves or change their own role.
  Use `UserRepository.findActiveByRole` / `findByActiveTrueAndApprovedTrueOrderByNameAsc` when you need people who can act.
- **Workflow transitions** live in `JiraService.transition`; the rule-free part is `applyPhaseChange` (also used by import).
  Non-admins: exactly one phase forward, only from a phase they own (Design=BA, Development=Developer, Testing/UAT=Tester).
  Guards: FSD + no open points to leave Design; no open blockers to leave Development. Admin may jump or go backwards;
  moving back to Development or earlier from a later phase increments `reopenCount`. Reaching Deployed/Closed sets progress to 100.
- **Every Jira mutation must write an `AuditService.record(...)`** (who, action, field, old, new). Use `AuditService.change(...)`
  for field updates: it ignores null/unchanged values and records the change.
- **Worklog (`WorklogService`).** Any contributor (ADMIN, BA, DEVELOPER, TESTER) may post on any Jira. `testingActivities`/`testingStatus`
  need TESTER or ADMIN; `validationStatus` needs BA, TESTER or ADMIN. At least one field is required. `entryDate` may not be in the
  future and is limited to 14 days back for non-admins. A new update copies `progressPercent`, `testingStatus` and `validationStatus` onto the
  Jira (audited) **only if its date is not older than the Jira's latest update**, so back-dated entries never roll progress back. Edits change
  text only; deletes are admin only. `raiseBlocker` creates a tracked `Blocker` via `JiraItemService.addBlocker`.
- **Timeline** (`WorklogService.timeline`) merges worklog entries with selected audit actions (`PHASE_CHANGED`, `CREATED`, `ASSIGNED`,
  blocker / open point / document events, `CARRIED_FORWARD`, `ESCALATED`). Other audit actions stay in the raw audit log.
- **Import (`ImportService`).** Admin only. Validates every row first (`Parsed`), then creates or updates: unknown status or project, bad dates or
  numbers and duplicate IDs are row errors (row skipped); unknown priority or unmatched people in an explicit BA/Developer/Tester column are
  warnings. Updates apply only non-empty cells. `dryRun=true` changes nothing. Limits: 10 MB, 5,000 rows, header within the first 15 rows,
  `.xlsx`/`.csv` only (checked by extension and file signature). No notifications are sent for imported assignments. Add new columns in
  `ImportMapping` and `ImportService.parse/create/update`.
  - *Release trackers.* `TabularReader` returns every visible sheet; `ImportService.scan` finds the header, skips repeated headers and section
    rows (at most two filled cells and no key), and switches to a new header when a row names a key column plus one more known column. Rows
    are parsed with the header of their table. `TrackerRules` (pure functions, unit tested) holds the tracker knowledge: stage cells
    (`stage`), phase and progress from the furthest started stage (`derive`), phase from free text (`phaseFromText`, used for a status cell
    that is prose and for rows with no readable stage, from the latest comment), keys inside annotated cells (`key`), role-labelled people
    (`people`), the dated comment log (`log`) and dates without a year (`looseDate`, `monthFromName`, `monthFirst`).
  - *Rules worth knowing.* Description is the title when no title column exists; Release + Version make the release name; Go Live or
    Delivery is the due date; the tracking month is a Month column, else the month named in the sheet or file name, else the release
    cell, else the default. Phase and progress worked out from stages never move a Jira backwards (`update` ignores everything derived
    from an older sheet). People match by exact name or e-mail, else a first name unique among the users (of that role when labelled);
    unmatched names are aggregated into one file-level note and kept in the new Jira's `businessInfo` with other free-text columns.
  - *Timeline history.* Dated comment lines become `WorklogEntry` rows with `imported = true`, saved oldest first (the newest gets the highest id,
    which "latest update" relies on) and de-duplicated by date and text on re-import. Imported entries are excluded from recent activity
    (`WorklogRepository.findRecent`), contributor counts and per-person statistics (`ReportingService.contributors`), and a `LatestUpdate` shows
    the author as "Imported".
- **Reports (`ReportingService`).** Computed in memory. `PhaseHistory` reconstructs the phase at any instant from `PHASE_CHANGED` audit rows
  (the "from" of the first change after that instant, otherwise the current phase); a Jira that did not exist yet has no phase. Keep writing
  `PHASE_CHANGED` for every transition or reports drift. "Done" = DEPLOYED or CLOSED. Weeks run Monday to Sunday in the server time zone.
- **Month** is a `yyyy-MM` string. Carry-forward moves non-done Jira, increments `carryForwardCount`, and keeps `createdMonth` for trend reporting.
- **Notifications** are always saved in-app; Teams webhook and e-mail delivery are best effort and never fail the request.
- **File uploads** are stored under `kanso.storage.dir/<jiraKey>/<uuid>-<sanitised name>`; paths are checked to stay inside the storage root.
  Downloads are sent as `attachment` with `nosniff`.
- **CSV export** quotes all cells and prefixes `'` to cells starting with `= + - @` (formula injection).
- **Errors.** `GlobalExceptionHandler` extends Spring's `ResponseEntityExceptionHandler`, so malformed JSON, missing parameters/parts,
  oversized uploads and unknown routes are 4xx with the standard error body, not 500. Do not add handlers for exceptions the base class handles.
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
| `kanso.registration.enabled` | | `true` - public sign-up page and endpoint |
| `kanso.registration.require-approval` | | `true` - new accounts stay pending until an admin approves |
| `kanso.seed.enabled` | | `true` - disable outside demos |
| PostgreSQL profile | `KANSO_DB_URL`, `KANSO_DB_USER`, `KANSO_DB_PASSWORD` | `localhost:5432/kanso` |

## Tests
Integration tests extend `ApiTestSupport` (login and JSON helpers) and each class uses its own in-memory H2 database so they cannot
interfere: `WorkflowIntegrationTest`, `UserManagementIntegrationTest`, `RegistrationDisabledTest`, `WorklogIntegrationTest`,
`ImportIntegrationTest` (CSV, Windows-1252, XLSX built with POI, and release trackers with stage columns, comment logs, several sheets and
repeated imports), `ReportsIntegrationTest`. They rely on the seeded demo data. `TrackerRulesTest` is a plain unit test of the tracker
parsing rules (no Spring). Test data is synthetic: never put a real tracker file in the repository.

## Known limitations
- Schema is managed by `spring.jpa.hibernate.ddl-auto=update`; new columns on existing tables carry defaults so upgrades work, but add
  Flyway/Liquibase before production.
- Column names avoid reserved words (`work_month`, `jira_key`, `is_read`, ...) so the same mapping works on H2 and PostgreSQL.
- No rate limiting on sign-in or sign-up (approval keeps new accounts harmless); add a gateway limit for internet-facing use.
  Sign-up reports an existing e-mail as a conflict, which reveals that the address is registered.
- No refresh tokens, password reset or e-mail verification; tokens expire after `expiration-minutes`.
- PDF export, Jira synchronisation and AI features are roadmap items.
