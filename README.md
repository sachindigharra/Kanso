# Kanso - Smart Delivery Management Platform

Kanso is a role-based delivery tracking system that sits between Jira and the delivery team. It replaces the Excel
trackers teams keep for day-to-day execution with a governed workflow, daily updates and timelines, a full audit trail,
Excel/CSV import, notifications and daily, weekly and monthly reports.

| Part | Folder | Stack |
| --- | --- | --- |
| Frontend | [client/](./client) | React 19, TypeScript, Material UI 9, Redux Toolkit, React Query, Recharts, Vite |
| Backend | [server/](./server) | Spring Boot 3.5, Java 21, Spring Security + JWT, JPA/Hibernate, H2 (dev) / PostgreSQL |

Detailed context for each part: [client/CONTEXT.md](./client/CONTEXT.md) and [server/CONTEXT.md](./server/CONTEXT.md).

## The problem it solves

Excel trackers have no workflow control, no audit history, manual copy/paste between months, no role-based
access, no analytics and no reminders. Kanso keeps the Jira ID as the anchor and adds everything around it.

## Features

### Sign-up, approval and user management
- **Self-registration** from the sign-in page. New accounts are always **Viewers** (read-only).
- **Approval:** new accounts stay *pending* and cannot sign in until an admin approves them (switchable, see
  [Configuration](#configuration)). Admins are notified of every request.
- Admins **approve or reject** registrations, **change roles**, and **activate or deactivate** accounts on the
  *Users & projects* page. Deactivating a user blocks their existing sessions immediately.
- Admins can still create accounts directly; those are active at once.

### Jira tracker (replaces the Excel tracker)
- One table for every Jira: phase, **progress bar**, BA / developer / tester, **latest update**, **next steps**,
  blockers, testing status, business validation status, priority and due date. Sort, filter by phase, project,
  month or "assigned to me", search, and export to CSV. Jira with no update for 3+ days are flagged.
- Jira ID, title, type, priority, sprint, release, client, business information, estimation, complexity, story points
  and due date; assignment and reassignment by admins.

### Import from Excel or CSV (admin)
- Upload `.xlsx` or `.csv` (comma, semicolon or tab separated; UTF-8 or Windows-1252) on the **Import** page.
- **Validate first:** a dry run shows, row by row, what would be created, updated or skipped and why. Then import.
- Rows are matched by Jira ID: unknown IDs are created, known IDs are updated from the non-empty cells (empty cells never
  clear data). Invalid rows are skipped and reported; valid rows are imported. Re-uploading a corrected file is safe.
- Flexible headers (`Jira ID`/`Key`, `Summary`/`Title`, `Status`/`Phase`...), common Jira statuses mapped to phases,
  dates as `yyyy-MM-dd`, `dd/MM/yyyy`, `31-Dec-2026`, `16-Sep` or Excel dates, people by name or e-mail. A downloadable template
  lists every column.
- **Release trackers are understood as they are kept in Excel** (no need to reshape the sheet):
  - Every visible sheet of a workbook is read. A month named in the sheet or file name ("March Release 2026") is the tracking month.
    Repeated header rows and titles such as "Defect List" are skipped, and a second table with its own header (`Defect ID`,
    `Parent Jira`, `Status`...) is read with that header.
  - `Description` is the title when there is no `Title` column; `CRITICAL` is the priority (Blocker/Urgent, Major, Minor);
    `Release` and `Version` make the release name; `Go Live` or `Delivery` is the due date. A key may carry notes
    (`ABC-12 (Legal UK)`) or be a Jira link.
  - With stage columns (SFD/Design %, Dev completion %, SIT %, UAT %, NRT %) instead of a status, the phase and progress are
    worked out from the furthest started stage (see `TrackerRules`); `NA`, `Done`, `100%` and `Not started` are understood. When
    nothing is readable, the latest dated comment decides. The check shows what was worked out for every row.
  - `Assignee` text such as `BA: Ana / Dev: Bo / Test: Cy` is matched to users by full name, e-mail or a unique first name.
    People without an account are named once per file and kept in the Jira notes, so nothing is lost.
  - The dated `Comment` log (`18/05: NRT completed`) becomes timeline entries marked **Imported**. They are history, so they are not
    shown as recent activity or credited to anyone. Importing the same sheet again adds only new lines, and an older sheet never moves
    a Jira backwards.
- Every created or changed Jira is written to the audit trail; each upload is logged.

### Worklog and activity tracking
Per Jira, team members post dated updates with:
- *What was completed today?* - *Current progress / status* (percentage and note) - *Planned next steps* -
  *Blockers or dependencies* (optionally raised as a tracked blocker) - *Tester activities and testing status* -
  *Business validation status* - *Comments*.
- Progress, testing status and business validation status of the latest update become the Jira's current values.
- Rules: contributors (admin, BA, developer, tester) post; testing fields need a tester or admin; business validation
  needs a BA, tester or admin; viewers read. Authors can correct the wording of their own updates; only admins delete.
  Updates can be back-dated 14 days (admins: any date).

### Jira timeline
Each Jira shows a date-wise history: daily updates (who, progress, testing, next steps), **status transitions**
(from and to), and key events (assignments, blockers, open points, documents, carry-forward, import). A progress chart
shows how completion evolved. Filter by updates, status changes or other events.

### Reports
- **Daily:** activities completed, open tasks (with who has not updated), blockers (tracked and reported), phase movements.
- **Weekly:** progress summary, Jira movement across statuses (start vs end of week, from-to matrix), completed vs
  pending work, activity per day.
- **Monthly:** team performance, closure statistics (created, closed, carried in, closure rate, average days to close),
  closed-by-type and a six-month trend.
- Historical phases are reconstructed from the audit trail, so past weeks and months stay accurate. Daily reports print cleanly.

### Workflow
`Design -> Development -> Testing -> UAT -> Ready for deployment -> Deployed -> Closed`

- **Business analyst section:** design status, FSD link, design changes, planned/actual dates, open points.
- **Developer section:** development status, code review (rejections counted), technical notes, dates, blockers, time tracking.
- **Tester section:** test case status, completion %, defects, UAT and production defects, execution hours.
- **Rules enforced by the server:** leaving Design needs an FSD and no open points; submitting for testing needs no
  open blockers; assigned team members advance one phase from the phase they own; only admins skip phases or move back
  (moving back from testing or later counts as a reopen).

### Roles

| Role | Can do |
| --- | --- |
| Admin / Project manager | Everything: create and edit Jira, assign, move any phase, approve users and set roles, import, month transition, audit log, delete updates |
| Business analyst | Update the design section of assigned Jira, open points, documents, advance Design, post updates, record business validation |
| Developer | Update the development section of assigned Jira, log time, add blockers, submit for testing, post updates |
| Tester | Update the testing section of assigned Jira, defects, sign-off, post updates with testing activities and status, record business validation |
| Viewer (default for sign-ups) | Read-only access to Jira, timelines, dashboards and reports |

### More
- **One-click month transition:** every Jira not yet deployed or closed moves to the next month; owner, status, progress and history are kept.
- **Audit trail:** who, what, when, old and new value for every change; per-Jira history plus a global admin log.
- **Dashboards:** project overview, needs-attention list, recent activity, BA / developer / tester performance.
- **Notifications and escalation:** in-app alerts (assignment, status change, blockers, comments, deadlines, missing FSD,
  new registrations) and a daily job (08:00) that escalates open points older than 5 days. Optional Microsoft Teams webhook and e-mail.
- **Knowledge repository:** TTD, WBS, FSD, deployment guide and lessons learned per Jira, as files or links.

### Look and feel
Modern responsive layout (sidebar on desktop, drawer on mobile), light and dark mode, skeleton loaders and empty states.
The interface follows the Stellantis visual identity: Stellantis Blue `#243782` with Tangerine, Mint, Orange and
Anthracite accents, and the Encode Sans Expanded font.

## Quick start

Prerequisites: JDK 21, Maven 3.9+, Node.js 20+ (developed with Node 26 / npm 11).

```bash
# 1. Backend (http://localhost:8080) - uses a local H2 database, no setup needed
cd server
mvn spring-boot:run

# 2. Frontend (http://localhost:5173) - proxies /api to the backend
cd client
npm install
npm run dev
```

Port 8080 already in use? Start the backend with `SERVER_PORT=8089` set (PowerShell: `$env:SERVER_PORT='8089'`) and the
frontend with `KANSO_API_URL=http://localhost:8089` set; the dev proxy then targets that port.

On first start the backend seeds demo data (users, a project, six Jira with a week of updates and history, and one pending
registration). **If you ran an earlier version, delete `server/data` once so the new demo data is created.**
Sign in with any of these (password `Kanso@123`):

| Email | Role |
| --- | --- |
| `admin@kanso.io` | Admin |
| `ba@kanso.io`, `ba2@kanso.io` | Business analyst |
| `dev@kanso.io`, `dev2@kanso.io` | Developer |
| `tester@kanso.io` | Tester |
| `viewer@kanso.io` | Viewer |
| `nina@kanso.io` | Pending registration (cannot sign in until approved) |

**Before any real deployment:** set `kanso.seed.enabled=false`, set a strong `KANSO_JWT_SECRET` (32+ characters) and
change or remove the demo accounts.

### Configuration

| Setting | Default | Purpose |
| --- | --- | --- |
| `kanso.registration.enabled` | `true` | Show and accept public sign-up. Turn off for internet-facing deployments that create users by hand |
| `kanso.registration.require-approval` | `true` | New accounts wait for admin approval. When `false` they are active Viewers immediately |
| `KANSO_JWT_SECRET` | dev value | JWT signing key, at least 32 characters |
| `KANSO_TEAMS_WEBHOOK`, `KANSO_MAIL_FROM` | empty | Optional Teams and e-mail delivery of notifications |

See [server/CONTEXT.md](./server/CONTEXT.md) for the full list.

### PostgreSQL
```bash
cd server
KANSO_DB_URL=jdbc:postgresql://localhost:5432/kanso KANSO_DB_USER=kanso KANSO_DB_PASSWORD=secret \
  mvn spring-boot:run -Dspring-boot.run.profiles=postgres
```

### Tests and builds
```bash
cd server && mvn test
cd client && npm run build && npm run lint
```

## Architecture

```
React SPA (client)  --HTTPS/JSON + JWT-->  Spring Boot REST API (server)  --JPA-->  PostgreSQL / H2
                                                    |-- file storage (documents)
                                                    |-- Excel / CSV import (POI, commons-csv)
                                                    |-- scheduler (escalations)
                                                    '-- Teams webhook / SMTP (optional)
```

### Data model
`User`, `Project`, `Jira` (core fields, progress, BA / developer / tester sections), `WorklogEntry`, `OpenPoint`,
`Blocker`, `JiraDocument`, `TimeEntry`, `AuditLog`, `Notification`.

## Roadmap (not built yet)
- PDF export and Power BI / Jasper reporting (CSV export exists today).
- Jira synchronisation (pull Jira ID, title and status from Jira Cloud/Server) instead of file upload.
- AI features: risk prediction for likely-delayed Jira and generated Jira summaries.
- Password reset, refresh tokens, e-mail verification and SSO.
