# Kanso client - context

React single-page app for the Kanso delivery management platform. Read this before changing the frontend.

## Stack
React 19, TypeScript 7 (native compiler), Vite, Material UI 9, Redux Toolkit (session + selected month), TanStack React Query
(server state), React Router, Axios, Recharts, `@fontsource/encode-sans-expanded`. Lint: oxlint.

## Run, build
```bash
npm install
npm run dev      # http://localhost:5173, proxies /api to http://localhost:8080 (see vite.config.ts)
npm run build    # tsc -b && vite build
npm run lint
```
Set `VITE_API_URL` to call a backend that is not reachable through the dev proxy (default base URL is `/api`).
If port 8080 is already taken, run the backend on another port (`SERVER_PORT=8089`) and point the dev proxy at it with
`KANSO_API_URL=http://localhost:8089 npm run dev` (PowerShell: `$env:KANSO_API_URL='http://localhost:8089'; npm run dev`).
Demo login: `admin@kanso.io` / `Kanso@123` (other seeded roles are listed in the root README).

## Visual identity (hard rule)
The UI follows the Stellantis identity and the workspace has a hook that rejects UI files (`.tsx`, `.css`, `.html`) with
off-palette colours, other fonts, or an invented logo.
- **Colours:** use `stla` in `src/design/colors.ts` (Stellantis Blue `243782`, Navy `002855`, Blue 2 `1d428a`, Light blue `c3d7ee`,
  Burnt orange `d45d00`, Tangerine `e94e24`, Mint `43aaa0`, Orange `eca935`, Anthracite `282b34`, white/black and a few greys).
  Never write another hex literal. Derive tints with MUI `alpha`, `lighten`, `darken`. The same tokens exist as CSS variables in `index.css`.
- **Font:** Encode Sans Expanded (loaded in `main.tsx`); it is wide, so the base font size is 13.
- **Logo:** do not draw the Stellantis logo. The sidebar shows the Kanso name with an MUI icon only.
- Dark mode is supported (`ThemeMode.tsx`); the sidebar is always Navy.

## Structure (`src/`)
| Path | Purpose |
| --- | --- |
| `api/types.ts` | TypeScript mirror of the server DTOs and enums. Keep in sync with `server/.../dto` |
| `api/http.ts` | Axios instance, token storage (`localStorage` key `kanso.token`), 401 handler, `errorMessage()` |
| `api/endpoints.ts` | One function per REST endpoint, grouped (`jiraApi`, `worklogApi`, `importApi`, `reportApi`, `userApi`, ...); `downloadFile` sends the auth header |
| `design/colors.ts` | Official tokens (`stla`) and the phase, priority, status, avatar and chart colour maps |
| `theme.ts`, `components/ThemeMode.tsx` | MUI theme builder (light/dark) and the provider with the persisted colour mode |
| `store/` | `authSlice` (user + token), `uiSlice` (selected month), typed hooks |
| `auth/` | `ProtectedRoute` (restores the session via `/auth/me`, optional `roles`), `permissions.ts` (UI role rules) |
| `components/` | `Layout` (sidebar, top bar, month filter, notifications, account menu), `AuthLayout`, `ui.tsx` (chips, `ProgressBar`, `StatCard`, `Section`, `EmptyState`, `UserAvatar`, form helpers), `charts.ts` (themed Recharts props), `Toast` |
| `utils/dates.ts` | Local-date helpers on `yyyy-MM-dd` / `yyyy-MM` strings (never `new Date('2026-11-30')`, which is UTC) |
| `pages/` | One file per screen. `pages/jira/` = tracker, detail, create/edit dialog, `WorklogForm`, `TimelineTab`; `pages/reports/` = daily, weekly, monthly views |

## Screens and routes
| Route | Screen | Access |
| --- | --- | --- |
| `/login`, `/register` | Sign in, sign up (new accounts are read-only Viewers awaiting approval) | public |
| `/` | Dashboard: KPIs, phase donut, monthly trend, needs-attention, recent activity, my open work | all |
| `/jiras` | Jira tracker table (progress, team, latest update, next steps, blockers, testing, validation), filters, sort, paging, CSV export | all |
| `/jiras/:id?tab=` | Jira detail: workflow stepper and tabs overview, timeline (post an update + history), design, development, testing, open points, blockers, documents, time, audit | all (edits depend on role) |
| `/reports/daily\|weekly\|monthly` | Reports with period navigation and print | all |
| `/performance` | BA / developer / tester performance tables | all |
| `/notifications` | Notification inbox | all |
| `/import` | Import from Excel / CSV: validate, then import. Row-by-row report with sheet, what was worked out (phase, progress, timeline entries) and file-level notes; a single project is preselected | admin |
| `/months` | Month transition | admin |
| `/team` | Approve or reject sign-ups, roles, activate/deactivate, create users, projects | admin |
| `/audit` | Global audit log, run escalation check | admin |

## Conventions and invariants
- **The server is the source of truth for permissions.** `auth/permissions.ts` and the `canEdit` flags only hide or disable
  controls. Always surface server errors with `errorMessage(error)` (toast or `Alert`).
- **Server state goes through React Query**, keyed `['jiras', ...]`, `['jira', id, ...]` (the timeline is `['jira', id, 'timeline']`),
  `['dashboard', ...]`, `['reports', ...]`, `['worklogs', ...]`, `['users', ...]`, `['notifications', ...]`. After a mutation invalidate the
  affected prefixes (posting an update invalidates jira, jiras, reports, dashboard and worklogs).
- **Redux holds only the session and the selected month.** The month selector filters the tracker, dashboard and performance pages.
- **Forms** keep values as strings, convert with `toNumber`, and pass through `clean()` so empty optional fields are omitted (the server
  treats `null` as "no change"; dates reject `""`). The worklog form sends progress only after the slider is touched.
- **MUI 9:** `Typography`, `Link` and `Box` no longer accept system props such as `fontWeight`, `textAlign` or `display` - put them in `sx`.
  Icon names use the `...Outlined` form (`DeleteOutlined`, `CheckCircleOutlined`).
- Role and phase strings must match the backend enums exactly. TypeScript is strict with `verbatimModuleSyntax` and
  `erasableSyntaxOnly`: use `import type` and `as const` objects instead of enums.
- Unauthorised responses (401) clear the session and redirect to `/login` via `setUnauthorizedHandler`.

## Tips
- With the native TypeScript compiler, `tsc` output may not appear when piped by some tools. Run
  `node_modules/@typescript/typescript-win32-x64/lib/tsc.exe -b --pretty false` (adjust the platform) to see diagnostics.

## Known limitations
- No automated UI tests yet; behaviour is covered by the backend integration tests and manual checks.
- The production bundle is a single chunk (~1.3 MB); split routes with `React.lazy` if load time matters.
- The token is kept in `localStorage`; move to httpOnly cookies if the threat model requires it.
