# Kanso client - context

React single-page app for the Kanso delivery management platform. Read this before changing the frontend.

## Stack
React 19, TypeScript, Vite, Material UI (v9), Redux Toolkit (session + selected month), TanStack React Query (server
state), React Router, Axios, Recharts. Lint: oxlint.

## Run, build
```bash
npm install
npm run dev      # http://localhost:5173, proxies /api to http://localhost:8080 (see vite.config.ts)
npm run build    # tsc -b && vite build
npm run lint
```
Set `VITE_API_URL` to call a backend that is not reachable through the dev proxy (default base URL is `/api`).
Demo login: `admin@kanso.io` / `Kanso@123` (other seeded roles are listed in the root README).

## Structure (`src/`)
| Path | Purpose |
| --- | --- |
| `api/types.ts` | TypeScript mirror of the server DTOs and enums (`PHASES`, `ROLES`, ...). Keep in sync with `server/.../dto` |
| `api/http.ts` | Axios instance, token storage (`localStorage` key `kanso.token`), 401 handler, `errorMessage()` |
| `api/endpoints.ts` | One function per REST endpoint, grouped (`jiraApi`, `itemApi`, `dashboardApi`, ...); `downloadFile` sends the auth header for downloads |
| `store/` | `authSlice` (user + token), `uiSlice` (selected month), typed hooks `useAppSelector` / `useAppDispatch` |
| `auth/` | `ProtectedRoute` (restores session via `/auth/me`, optional `roles`), `permissions.ts` (UI role rules) |
| `components/` | `Layout` (app bar, month selector, role-aware nav, notification badge), `Toast`, `ui.tsx` (chips, `EnumSelect`, `DateField`, formatters) |
| `pages/` | One file per screen; `pages/jira/` holds the Jira list, create/edit dialog and the detail view with its tabs |

## Screens and routes
| Route | Screen | Access |
| --- | --- | --- |
| `/login` | Sign in | public |
| `/` | Project dashboard (cards, phase distribution, monthly trend) | all |
| `/jiras`, `/jiras/:id` | Jira list with filters and CSV export; Jira detail (workflow stepper + tabs: overview, design, development, testing, open points, blockers, documents, time, history) | all (edits depend on role) |
| `/performance` | BA / developer / tester performance tables | all |
| `/notifications` | Notification inbox | all |
| `/months` | Month transition (carry forward open Jira) | admin |
| `/team` | Users, roles, projects | admin |
| `/audit` | Global audit log, run escalation check | admin |

## Conventions and invariants
- **The server is the source of truth for permissions.** `auth/permissions.ts` and the `canEdit` flags in
  `JiraDetailPage` only hide or disable controls; never rely on them for security. Always surface server errors with
  `errorMessage(error)` (toast or `Alert`).
- **Server state goes through React Query**, keyed `['jiras', ...]`, `['jira', id, ...]`, `['dashboard', ...]`,
  `['notifications', ...]`. After a mutation, invalidate the affected keys (the Jira form invalidates everything).
- **Redux holds only the session and the selected month.** The month selector in the app bar filters the Jira list,
  dashboards and performance pages; an empty string means all months.
- **Forms**: keep field values as strings in local state, convert with `toNumber`, and pass through `clean()` so empty
  optional fields are omitted instead of sent as `""` (the server treats `null` as "no change"; dates reject `""`).
- Section forms (`SectionForms.tsx`) are re-mounted when the Jira phase changes (`key` includes the phase) because a
  transition can update statuses and dates on the server.
- Role strings (`ADMIN`, `BUSINESS_ANALYST`, `DEVELOPER`, `TESTER`, `VIEWER`) and phase names must match the backend enums exactly.
- TypeScript is strict with `verbatimModuleSyntax` and `erasableSyntaxOnly`: use `import type` and `as const` objects instead of enums.
- Unauthorised responses (401) clear the session and redirect to `/login` via `setUnauthorizedHandler`.

## Known limitations
- No automated UI tests yet; behaviour is covered by the backend integration tests and manual checks.
- The production bundle is a single chunk (~1.2 MB); split routes with `React.lazy` if load time matters.
- The token is kept in `localStorage`; move to httpOnly cookies if the threat model requires it.
