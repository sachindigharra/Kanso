# Kanso - Smart Delivery Management Platform

Kanso is a role-based delivery tracking system that sits between Jira and the delivery team. It replaces the
Excel trackers teams keep for day-to-day execution with a governed workflow, a complete audit trail,
month-to-month carry-forward, notifications and performance dashboards.

| Part | Folder | Stack |
| --- | --- | --- |
| Frontend | [client/](./client) | React 19, TypeScript, Material UI, Redux Toolkit, React Query, Recharts, Vite |
| Backend | [server/](./server) | Spring Boot 3.5, Java 21, Spring Security + JWT, JPA/Hibernate, H2 (dev) / PostgreSQL |

Detailed context for each part: [client/CONTEXT.md](./client/CONTEXT.md) and [server/CONTEXT.md](./server/CONTEXT.md).

## The problem it solves

Excel trackers have no workflow control, no audit history, manual copy/paste between months, no role-based
access, no analytics and no reminders. Kanso keeps the Jira ID as the anchor and adds everything around it.

## Features

### Jira management
- Jira ID, title, type (feature, enhancement, bug fix, production issue, task), priority, sprint, release, client,
  business information, estimation, complexity, story points and due date.
- Assignment of a Business Analyst, Developer and Tester per Jira; reassignment by admins.
- Search and filter by month, phase, project, free text, or "assigned to me".

### Workflow
`Design -> Development -> Testing -> UAT -> Ready for deployment -> Deployed -> Closed`

- **Business analyst section:** design status, FSD link, design changes count, planned/actual dates, open points.
- **Developer section:** development status, code review status (rejections counted automatically), technical notes,
  planned/actual dates, blockers, time tracking.
- **Tester section:** test case status, completion %, defects, UAT and production defects, execution hours.
- **Workflow rules enforced by the server:**
  - Leaving Design requires an FSD (link or document) and no unresolved open points.
  - Submitting for testing requires no unresolved blockers.
  - Assigned team members can only advance a Jira one phase, from the phase they own.
  - Only admins can skip phases or move a Jira backwards; moving back from testing or later counts as a reopen.

### Roles

| Role | Can do |
| --- | --- |
| Admin / Project manager | Create and edit Jira, assign and reassign, move any phase, manage users and projects, month transition, audit log, all reports |
| Business analyst | Update the design section of assigned Jira, add and resolve open points, upload documents, advance Design |
| Developer | Update the development section of assigned Jira, log time, add blockers, submit for testing |
| Tester | Update the testing section of assigned Jira, track defects, sign off Testing and UAT |
| Viewer | Read-only access to Jira, dashboards and reports |

### One-click month transition
Select the source and target month and every Jira that is not yet deployed or closed moves forward. Owner, status,
progress, open points, documents and history are kept, a carry-forward counter is incremented and every move is
written to the audit trail.

### Audit trail
Every change records who, what, when, the old value and the new value (for example `phase: DEVELOPMENT -> TESTING`).
Per-Jira history is on the Jira page; admins get a global audit log.

### Dashboards and analytics
- **Project dashboard:** total, completed, in progress, blocked and overdue Jira, phase distribution, monthly trend
  (created / closed / delayed).
- **Business analysts:** Jira handled, average design time, open points per Jira, FSD revisions, delayed designs,
  efficiency (completed / assigned).
- **Developers:** assigned and completed Jira, average development time, reopened Jira, code review rejections,
  blocked Jira, performance (completed story points / assigned story points).
- **Testers:** Jira tested, defects, UAT and production defects, test coverage, execution time.
- **Export:** Jira list to CSV (opens in Excel).

### Notifications and escalation
In-app notifications (with an unread badge) for assignment, status change, blocker added, open point added, code review
rejection, deadline near/overdue and missing FSD. A daily job (08:00) escalates open points older than
5 days to the BA and all admins. Admins can trigger the check on demand from the Audit log page.
Optional delivery to a Microsoft Teams incoming webhook and to e-mail (see server configuration).

### Knowledge repository
Each Jira stores TTD, WBS, FSD, deployment guide and lessons learned as uploaded files or links.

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

On first start the backend seeds demo data. Sign in with any of these (password `Kanso@123`):

| Email | Role |
| --- | --- |
| `admin@kanso.io` | Admin |
| `ba@kanso.io`, `ba2@kanso.io` | Business analyst |
| `dev@kanso.io`, `dev2@kanso.io` | Developer |
| `tester@kanso.io` | Tester |
| `viewer@kanso.io` | Viewer |

**Before any real deployment:** set `kanso.seed.enabled=false`, set a strong `KANSO_JWT_SECRET` (32+ characters) and
change or remove the demo accounts.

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
                                                    |-- scheduler (escalations)
                                                    '-- Teams webhook / SMTP (optional)
```

### Data model
`User`, `Project`, `Jira` (core fields plus BA, developer and tester sections), `OpenPoint`, `Blocker`,
`JiraDocument`, `TimeEntry`, `AuditLog`, `Notification`.

## Roadmap (not built yet)
- PDF export and Power BI / Jasper reporting (CSV export exists today).
- Jira synchronisation (import Jira ID, title and status from Jira Cloud/Server).
- AI features: risk prediction for likely-delayed Jira and generated Jira summaries.
- Password reset, refresh tokens and SSO.
