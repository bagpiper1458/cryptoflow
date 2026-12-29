# CryptoFlow Frontend

CryptoFlow provides an authenticated workspace for AES-GCM operations,
personal history and [matrix jobs](#matrix-job-management), alongside a
public dashboard for archived JMH measurements.

## Tech Stack

| Technology | Version |
|---|---|
| Node.js | 26.15.0 |
| npm | 11.21.3 |
| React / React DOM | 19.3.1 |
| TypeScript | 6.0.3 |
| Vite | 8.4.2 |
| React Router | 8.5.4 |
| Tailwind CSS / Vite plugin | 4.3.5 |
| Lucide React | 1.91.0 |
| ESLint | 10.17.0 |
| Vitest | 5.1.2 |
| @vitest/coverage-v8 | 5.1.2 |
| @testing-library/react | 16.3.3 |
| @testing-library/dom | 10.4.2 |
| @testing-library/user-event | 14.6.15 |
| @testing-library/jest-dom | 8.0.0 |
| jsdom | 31.3.0 |
| MSW | 3.0.11 |
| @playwright/test | 1.66.1 |
| CI | GitHub Actions on Ubuntu 24.04 |
| Quality Gates | Vitest global thresholds; required status checks and GitHub branch protection |
| Axios | Locked in `package-lock.json` |
| Recharts | 3.11.3 |
| Web Crypto, TextEncoder/TextDecoder, Base64 | Browser APIs |

Versions reflect the locally reported environment. Dependencies are locked in `package-lock.json`.

## Getting Started

From `frontend/`, install the locked dependencies and start the development server:

```bash
npm ci
npm run dev
```

Open http://127.0.0.1:5173/. The Vite server binds to loopback with strict port 5173.
On Windows PowerShell, use `npm.cmd` in place of `npm`.
The page shell renders independently, but live backend status requires Spring Boot and its configured MariaDB database. Start them from the repository root following the [main README](../README.md), and keep the backend running in a separate terminal.
The public `/benchmarks` page renders archived JMH data without either backend service.

## Project Structure

```text
e2e/
├── helpers/
│   ├── auth.ts
│   ├── crypto.ts
│   ├── jobs.ts
│   └── operations.ts
├── smoke.spec.ts
├── public-routes.spec.ts
├── authentication.spec.ts
├── crypto.spec.ts
├── dashboard-history.spec.ts
├── jobs.spec.ts
├── user-isolation.spec.ts
└── responsive.spec.ts
playwright.config.ts
vite.e2e.config.ts
vitest.config.ts
scripts/
└── generate-benchmark-data.mjs
src/
├── data/             # Generated static JMH measurements
│   └── benchmarkResults.ts
├── api/              # Axios client, error normalization, endpoint wrappers
│   ├── client.ts
│   ├── errors.ts
│   ├── statusApi.ts
│   ├── authApi.ts
│   ├── cryptoApi.ts
│   ├── jobApi.ts
│   ├── jobErrors.ts
│   └── userApi.ts
├── types/            # API contracts
│   ├── api.ts
│   ├── auth.ts
│   ├── crypto.ts
│   ├── jobs.ts
│   └── user.ts
├── components/       # Reusable UI components
│   ├── AuthForm.tsx
│   ├── AuthIntegration.test.tsx
│   ├── BackendStatus.tsx
│   ├── BackendStatus.test.tsx
│   ├── Breadcrumbs.tsx
│   ├── PageLoading.tsx
│   ├── PagePlaceholder.tsx
│   ├── WorkspaceHeader.tsx
│   ├── WorkspaceSidebar.tsx
│   ├── benchmarks/
│   │   └── ComparisonChart.tsx
│   ├── crypto/
│   │   ├── CryptoForm.tsx
│   │   └── CryptoForm.test.tsx
│   ├── dashboard/
│   │   ├── StatCard.tsx
│   │   ├── OperationDistribution.tsx
│   │   └── RecentActivity.tsx
│   ├── jobs/          # Form, filters, list, badge, details and pagination
│   └── history/
│       ├── OperationTable.tsx
│       └── Pagination.tsx
├── contexts/         # In-memory authentication session
│   ├── AuthContext.ts
│   └── AuthProvider.tsx
├── hooks/
│   ├── useAuth.ts
│   ├── useDashboard.ts
│   ├── useJobs.ts
│   ├── useJobActions.ts
│   ├── useJobPolling.ts
│   └── useOperationHistory.ts
├── layouts/          # Public and authenticated page shells
│   ├── PublicLayout.tsx
│   └── WorkspaceLayout.tsx
├── pages/            # Route-specific page components
│   ├── DashboardPage.test.tsx
│   ├── JobsPage.tsx
│   ├── JobsPage.test.tsx
│   └── HistoryPage.test.tsx
├── routes/
│   ├── AppRoutes.tsx
│   └── ProtectedRoute.tsx
├── test/             # Shared component test infrastructure
│   ├── setup.ts
│   └── mocks/
│       ├── handlers.ts
│       ├── jobHandlers.ts
│       └── server.ts
├── utils/
│   ├── cryptoValidation.ts
│   ├── cryptoValidation.test.ts
│   ├── encoding.ts
│   ├── encoding.test.ts
│   ├── formatters.ts
│   └── formatters.test.ts
├── App.tsx           # BrowserRouter and AuthProvider composition
├── index.css         # Tailwind CSS and design tokens
└── main.tsx          # React entry point
```

React Router uses declarative nested routes and `Outlet` to render pages inside the appropriate public or authenticated workspace layout.
Tailwind CSS is integrated through `@tailwindcss/vite`; design tokens are defined using `@theme` in `src/index.css`.
Lucide React supplies SVG icons.
The standalone `vitest.config.ts` in the frontend root configures Node
utility tests, jsdom component tests, React transformation and expanded
V8 source coverage.

## Routes

| Path | Page | Current status | Access |
|---|---|---|---|
| `/` | Home | Landing page with backend status | Public |
| `/login` | Login | Functional form | Public; authenticated redirect implemented |
| `/register` | Register | Functional form | Public; authenticated redirect implemented |
| `/dashboard` | Dashboard | Live statistics, distribution chart, recent activity | Authenticated |
| `/encrypt` | Encryption | AES-128-GCM text encryption form | Authenticated |
| `/decrypt` | Decryption | AES-128-GCM payload decryption form | Authenticated |
| `/history` | Operation History | Personal statistics and server-side paginated operation metadata | Authenticated |
| `/jobs` | Matrix Jobs | Submit, browse, inspect and cancel queued verification jobs | Authenticated |
| `/benchmarks` | Performance Benchmarks | Archived JMH charts, amortization and allocation analysis | Public |
| `*` | Not Found | Client-side 404 page | Public |

Protected routes redirect unauthenticated users to login. Login and registration implement authenticated redirects to the dashboard (manual redirect check passed in Step 4.10). The homepage requests the public backend status; backend authorization remains independent of frontend navigation.
Production hosting must support SPA history fallback for frontend routes while preserving backend API routing.

## Route-based Lazy Loading and Bundle Optimization

- Home and Not Found remain eager. The eight lazy pages are Login, Register,
  Dashboard, Encryption, Decryption, History, Jobs and Benchmarks.
- Each lazy route is wrapped in a route-level `Suspense` boundary in
  `AppRoutes.tsx`. The shared `PageLoading.tsx` component uses an accessible
  status message and a reduced-motion-aware loading indicator.
- Public and workspace layouts, `ProtectedRoute`, and the in-memory
  authentication provider remain outside the lazy page boundary, so navigation
  and session ownership are preserved across route transitions.
- Vite automatically extracts route-specific and shared dependencies, including
  the shared Recharts chart chunk and common authentication and crypto forms.
  The original lazy-loading change required no new dependency, manual chunk
  configuration, warning-limit change, backend endpoint or migration.

A loading fallback does not itself handle a failed dynamic import; a dedicated
chunk-load error recovery policy and automated tests remain future work.
Production deployment must preserve SPA routing and provide appropriate asset
and API hosting; Vite preview is a local verification tool, not production hosting.

### Step 6.5 local bundle observations

On 2026-12-29 (UTC+08:00), TypeScript compilation and the Vite production
build passed. Vite transformed 3,005 modules, preserving eight lazy-loaded
pages. ESLint reported zero errors and zero warnings. The emitted sizes
matched [Step 6.4](#step-64-local-bundle-observations).

| JavaScript | Minified | Gzip |
|---|---:|---:|
| Main entry | 341.05 kB | 110.76 kB |
| JobsPage (independent chunk) | 24.94 kB | 8.49 kB |
| CategoricalChart (largest) | 358.00 kB | 104.16 kB |

### Step 6.4 local bundle observations

On 2026-12-28 (UTC+08:00), TypeScript compilation and Vite production
bundling passed. Vite transformed 3,005 modules and retained all eight
lazy-loaded pages. ESLint reported zero errors and zero warnings.
These measurements describe the emitted files in that build.

| JavaScript | Minified | Gzip |
|---|---:|---:|
| Main entry | 341.05 kB | 110.76 kB |
| JobsPage (independent chunk) | 24.94 kB | 8.49 kB |
| CategoricalChart (largest) | 358.00 kB | 104.16 kB |

### Step 6.3 local bundle observations

The 2026-12-27 production build and ESLint passed. JobsPage retained its
own lazy chunk. These sizes describe one build and do not measure load time.

| JavaScript | Minified | Gzip |
|---|---:|---:|
| Main entry | 341.05 kB | 110.75 kB |
| JobsPage | 24.94 kB | 8.48 kB |
| CategoricalChart (largest) | 358.00 kB | 104.16 kB |

### Before and after bundle measurements

The following measurements and preview checks document the earlier lazy-loading rollout.

| Metric | Before (PR #40 baseline) | After lazy loading |
|---|---:|---:|
| Entry JavaScript (minified) | 854.67 kB | 341.09 kB |
| Entry JavaScript (gzip) | 252.89 kB | 110.78 kB |
| Largest emitted JS chunk (minified) | 854.67 kB | 357.95 kB |
| CSS (minified) | 24.31 kB | 24.39 kB |
| CSS (gzip) | 5.28 kB | 5.32 kB |
| Total emitted JS (approximate sum) | 854.67 kB | 864.10 kB |
| Total emitted JS gzip (approximate sum) | 252.89 kB | 263.98 kB |
| Vite build time (one observed run) | 495 ms | 422 ms |
| Default 500 kB chunk-size warning | Present | Absent |

The minified entry chunk decreased by **60.09%** and gzip entry chunk by
**56.19%**. The largest emitted JavaScript chunk is the 357.95 kB shared
`CategoricalChart` chunk; the benchmark feature chunk is 102.96 kB.
The overall emitted JavaScript size increased slightly; the performance benefit
is deferring nonessential JavaScript from the initial page load. These are
bundle-size comparisons, not measured page-load-time or throughput improvements.
Build timings are individual observations, not a controlled benchmark.

A local production-preview browser check with cache disabled showed one
initial JavaScript request (HTTP 200, approximately 341 kB resource and
110 kB transferred). No benchmark, dashboard, chart, crypto form or history
chunks were loaded on the homepage. In-app navigation to Benchmarks then
requested its feature and shared chart chunks (HTTP 200; approximately
29 kB and 103 kB transferred). Slow-network emulation confirmed the route
loading fallback and preserved header. The initial homepage status API
returned HTTP 502 while the backend was unavailable; subsequent status
HTTP 200 and refresh were reported after starting the local backend.

## Application Layout and Navigation

`PublicLayout` renders home, login, registration, benchmarks, and the not-found page. Its header exposes a dashboard link and logout when authenticated.

`ProtectedRoute` wraps `WorkspaceLayout`, which renders dashboard, encryption, decryption, history and matrix jobs. The workspace includes a sidebar with active-route highlighting, a header with user information and logout, route-aware breadcrumbs, and a shared footer. Benchmarks and Back to Home lead to public pages using in-app links; authentication remains in memory across layout changes.

The default Tailwind `lg` breakpoint (1024 CSS pixels) switches between top navigation on smaller screens and a left sidebar on desktop. Navigation is always visible, rather than using a hamburger menu. The workspace uses two navigation columns below the `sm` breakpoint, four columns from `sm` to below `lg`, and a single sidebar column at `lg` and above.

## User Dashboard

- The authenticated dashboard displays the current user's total successful operations, encryption and decryption counts, and the five latest operations.
- Recharts renders a responsive operation distribution donut chart with counts, percentages, tooltips, and a dedicated zero-operation state.
- `useDashboard` fetches statistics and the first five history records in parallel, using explicit bearer authentication and `AbortController` cleanup. Refresh and retry reissue both requests.
- Reusable `StatCard`, `OperationDistribution`, and `RecentActivity` components separate presentation from data fetching; shared formatters display numbers, percentages, and timestamps in the browser's local timezone.
- User information is reused from the authenticated context; dashboard content is remounted when the session token changes.
- Loading, error, and empty states are implemented. The existing `BackendStatus` component is reused after dashboard data loads, with independent status retry.
- Dashboard actions navigate to functional encryption and decryption pages and the functional operation history page.

The dashboard uses existing APIs; no backend API or database schema changes are needed. Statistics and history are separate requests, not a single database snapshot. A failure of either request shows the dashboard error state. The public status endpoint checks application liveness, not database readiness.

### Dashboard data flow

```text
AuthContext (user, accessToken)
    -> DashboardPage / DashboardContent
    -> useDashboard(accessToken)
        -> GET /api/v1/crypto/statistics
        -> GET /api/v1/crypto/operations?page=0&size=5
    -> StatCard / OperationDistribution / RecentActivity
    -> BackendStatus (independent GET /api/v1/status after data loads)
```

Statistics and history wrappers accept optional abort signals. The history API supplies newest-first ordering. Dashboard refresh does not reload the SPA; refreshing the browser itself clears the in-memory session. The chart and activity panels stack on smaller viewports and display side by side at the default `xl` breakpoint (1280 CSS pixels). Statistics cards use one column below `sm`, two columns from `sm` to below `xl`, and four at `xl` and above.

## Encryption and Decryption

- Authenticated `/encrypt` and `/decrypt` pages share `CryptoForm`, with mode-specific input, actions, and result display.
- `encoding.ts` provides strict standard Base64 decoding (canonical padded or unpadded), byte encoding, and UTF-8 conversion. Invalid Unicode input is rejected; decrypted non-UTF-8 data is displayed as Base64.
- `cryptoValidation.ts` validates decoded 16-byte keys, nonempty UTF-8 plaintext up to 65,536 bytes, optional UTF-8 AAD up to 4,096 bytes, and decoded payloads of 28–65,564 bytes (up to 87,420 Base64 characters). The server remains authoritative for validation.
- Encryption keys can be generated with browser `crypto.getRandomValues()` in a secure context, shown or hidden, and explicitly copied. Nonces are generated by the backend.
- Existing authenticated AES-GCM endpoints perform encryption and decryption. Results can be copied, and users can navigate to the opposite operation or dashboard. Keys and AAD must be retained by the caller; sensitive values are not transferred automatically between pages.
- A request guard and disabled fieldset prevent concurrent submissions from the same form. Optional `AbortSignal` support cancels the client request on unmount. Input edits and Clear remove stale results and errors; navigation and logout discard form state.
- Successful operations update dashboard statistics, recent activity and history when the corresponding page is revisited.
- The API also accepts empty plaintext. The browser requires nonempty text for encryption. Both Crypto POSTs have a separate [393,216-byte JSON limit](#request-body-limits-and-recovery).

This is a server-side text encryption demonstration, not a zero-knowledge or client-side encryption service. Base64 is an encoding, not encryption. Keys, plaintext and AAD are sent to the backend as applicable; the local HTTP environment must use test data only. Clipboard access can fail and copied values may remain in the system clipboard. Form cleanup is not secure memory erasure, and aborting a client request does not guarantee cancellation or rollback on the server. Duplicate-submission protection is not server-side idempotency. Files, binary input forms, and persistent key management are outside the current scope.

### Cryptographic operation flow

```text
EncryptPage / DecryptPage -> CryptoForm (mode, authenticated session)
    -> prepareCryptoInput -> strict Base64 / UTF-8 utilities
    -> encrypt / decrypt (Bearer JWT, optional AbortSignal)
    -> POST /api/v1/crypto/encrypt or /crypto/decrypt
    -> Bearer checks -> JSON body limit -> DTO and decoded input validation
    -> Spring Boot JCA AES-GCM -> successful operation metadata in MariaDB
    -> result display / explicit clipboard action
    -> Dashboard (refetch statistics and latest-five metadata on return)
```

### Local browser round trip

To exercise the browser encryption service, open `/encrypt`, generate a test key or supply a valid Base64 AES-128 key, enter UTF-8 plaintext and optional AAD, and submit. Copy the resulting payload and retain the key and AAD separately before navigating to `/decrypt`. Supply the same key, payload and AAD to recover the original text. Return to the dashboard to verify updated counts and recent metadata. Use test data only; do not put keys or plaintext into saved notes, logs, or screenshots.

## Operation History and Pagination

- Authenticated `/history` displays the current user's successful-operation statistics and paginated metadata, using existing statistics and history APIs.
- `useOperationHistory` manages independent history and statistics effects, with request keys and `AbortController` cleanup. Page and size changes fetch history only; refresh and retry fetch both endpoints.
- `OperationTable` renders a semantic table at 640 CSS pixels and above, and compact mobile records below that breakpoint. It displays operation ID, type and local-time timestamp using existing formatters and backend ordering.
- `Pagination` supports first, previous, numbered, next and last accessible page navigation, with up to five visible numbered buttons. The UI uses one-based page numbers; API page indexes start at zero.
- Page size defaults to 5, with options 5, 10, 20, 50 and 100. Changing size returns to the first page; refresh preserves page and size. Navigation respects the backend maximum page index of 10,000.
- Independent loading and error states, empty-account and out-of-range-page states, retry, refresh, and a link to encryption for empty accounts are implemented.
- History content is keyed by the session token. Leaving the page or switching sessions resets local pagination state; no history state is persisted to browser storage.
- No new dependencies, backend API changes or database migrations are required.

The backend enforces user ownership and provides newest-first ordering by timestamp and ID. Only successful operation metadata is returned; keys, plaintext, ciphertext and AAD are not stored in operation records. Offset-based pagination can shift when records are added concurrently. Statistics and history are independent requests, not an atomic database snapshot. Page and size are not stored in the URL. Filtering, deletion and export are outside this milestone. Client request cancellation does not guarantee server-side cancellation. Step 5.3 tests dashboard/history abort signals on unmount; additional cancellation race-condition tests remain planned.

### History data flow

```text
AuthContext -> HistoryPage / HistoryContent (session-keyed)
    -> useOperationHistory(accessToken, page, size)
        -> GET /api/v1/crypto/operations?page=0&size=5
        -> GET /api/v1/crypto/statistics (initial load / refresh / retry)
    -> StatCard / OperationTable / Pagination
    -> page or size change: fetch only requested history page
    -> refresh or retry: fetch history and statistics
```

## Matrix Job Management

Open **Jobs** under **RESEARCH**, above Benchmarks. The protected
`/jobs` route loads [JobsPage](src/pages/JobsPage.tsx) inside
`WorkspaceLayout` with the breadcrumb **Dashboard / Matrix Jobs**.
Select a row to open its details on the same page.

### Workspace components

JobsPage mounts [useJobs](src/hooks/useJobs.ts) once and passes state and
callbacks to the [job components](src/components/jobs). The components do
not start their own polling streams.

| Component | Purpose |
|---|---|
| `MatrixJobForm` | Validate inputs, preserve them on failure and block duplicate submissions |
| `JobFilters` | Choose All statuses or a single state and the server page size |
| `JobList` | Distinguish idle, loading, empty, success, stale data and unavailable data |
| `JobDetails` | Show the full UUID, available timestamps, result or safe failure message and eligible action |
| `JobStatusBadge` | Display a text label, icon and color in both JobList and JobDetails |
| `JobPagination` | Use the server totals, page and `hasNext` to bound previous and next |

### Submit and inspect a verification

| Field | Default | Supported values |
|---|---|---|
| Matrix type | TOEPLITZ | TOEPLITZ, CIRCULANT |
| Dimension | 128 | 64, 128, 256, 512 |
| Vector count | 16 | Integers 1–256 |
| Fixture | STANDARD_1 | STANDARD_1, IDENTITY |

HTTP 202 supplies an ID and job type. The next read supplies the state,
which may already be terminal. A successful comparison shows the matrix
type, dimension, vectors verified and whether all results matched.
`SUCCEEDED` with `allMatched=false` displays **Completed — Comparison mismatch**.
A `FAILED` job has a separate execution error. A job cancelled internally
after starting can have a start time. The UI shows available timestamps in
local time. Matrix jobs create no AES-GCM history.

### List, filter and select

Choosing **All statuses** omits the status parameter. Other choices are
`QUEUED`, `RUNNING`, `SUCCEEDED`, `FAILED` and `CANCELLED`. The initial page
size is 10. Changing the filter or choosing 5, 10, 20 or 32 rows resets
the page to zero. The server orders and pages a fresh owner snapshot on
each read. Offsets can shift. A cycle can correct an out-of-range page once.

Selection survives page and filter changes. The reader checks the current
page, reuses an unexpired selected terminal result when available and fetches
individual detail only when needed. A confirmed detail 404 clears the
selection and reconciles the list. A recoverable error can leave the last
usable data visible with a stale warning.

### Controlled polling and expiration

[useJobPolling](src/hooks/useJobPolling.ts) coordinates one read cycle at
a time, starting on mount when visible. Manual refresh coalesces with an
in-flight read. After a successful read, an owner-wide `activeCount` above
zero schedules the next normal read five seconds later, even on a filtered
page containing no active rows. Zero stops that periodic schedule. Manual
refresh, visibility changes, mutations and expiration can still trigger reads.

One timer chooses between normal polling, recovery and the earliest visible
terminal expiry. It waits at least one second for an overdue expiry and
remembers checked times to avoid an immediate loop under clock skew.
The server decides whether a job is still visible. Hiding the document
clears scheduled polling. Returning to the page respects outstanding
deadlines. Network errors, timeouts and 503 allow up to three automatic
read retries after 5, 10 and 20 seconds. Success resets the failure count.

### Mutations and shared request budgets

[useJobActions](src/hooks/useJobActions.ts) guards both mutations
synchronously. Only a selected `QUEUED` job offers **Cancel job**. Dispatch
can win the race. The UI waits for the confirmed snapshot and preserves
its timestamps. A 409 prompts reconciliation with the server. An uncertain
submission may already have been accepted. Check the list before trying
again. Aborting a request cannot undo a server operation. Neither POST is
automatically retried.

The [server budgets](../docs/ASYNC_JOBS.md#84-global-and-per-user-rate-limits)
pair list with detail (POLL) and submission with cancellation (SUBMIT).
A rate-limit 429 pauses that budget separately. Manual refresh and
invalidation respect POLL cooldown. Active and retained quota errors have
their own messages and do not start a rate cooldown.

[jobErrors](src/api/jobErrors.ts) parses `Retry-After` as delta-seconds.
Zero is valid and parses to zero milliseconds. Both hooks impose at least
one second before retry eligibility. A missing, negative or malformed value
falls back to 60 seconds. An unrepresentable delay blocks automatic recovery.
Long finite waits use bounded timer slices and recheck a monotonic deadline.

### Session and response isolation

Changes to the query or mutation outcomes invalidate earlier reads.
Generation checks and abort signals discard stale responses. Changing
the authenticated user or token replaces the in-memory reader and actions
during render. Cleanup aborts obsolete requests and clears timers. A 401
stops polling and the existing provider handles rejection of the current
session. There is no persistent job cache or cross-tab polling coordination.

### Responsive behavior and accessibility

The layout wraps long IDs, labels form controls and exposes loading and
error feedback. Keyboard users can select a job, move focus to its details
and return to the list. Chromium checks included viewport geometry,
overflow, keyboard focus and accessible names at 1440 × 900, 768 × 1024,
390 × 844 and 320 × 720. This leaves physical devices, full screen-reader
support and broader cross-browser behavior unverified.

## Performance Benchmark Dashboard

- Public `/benchmarks` route displays archived JMH results without login, Spring Boot, MariaDB, or a benchmark-specific API.
- `scripts/generate-benchmark-data.mjs` reads the archived matrix and AES JMH JSON files and generates `src/data/benchmarkResults.ts`. The reported dataset contains 30 matrix and six AES configurations, with 360 primary measurement observations (two forks of five measurement iterations per configuration).
- Recharts visualizes Naive and Dynamic matrix preparation, repeated evaluation and single-use end-to-end costs for N = 4, 16, 64, 256 and 512, including speedup and latency reduction.
- The dashboard presents modeled amortized cost and continuous crossover estimates as fixed-matrix reuse increases. Estimates are not direct batch-workload measurements.
- Experimental AES-128 single-block encryption and decryption are compared against the Naive, Dynamic and JCA reference implementations. Memory allocation is reported as bytes allocated per operation, not retained or peak memory.
- Responsive summary cards, comparison charts, tooltips, tables, methodology and research limitations communicate the measured trade-offs.

Peak observed repeated matrix evaluation speedup is 4.80x at N = 256
(79.18% lower mean latency relative to the current naive Java baseline).
Experimental AES-128 encryption shows a 0.72% lower mean time with overlapping
JMH-reported error intervals; decryption shows a 4.50% lower mean time.
These are implementation- and workload-specific measurements, not a
general AES speedup or a benchmark of the production-facing JCA AES-GCM API.
No raw benchmarking workloads are executed in the browser; the page
visualizes archived data.

See [Benchmark Report](../benchmarks/BENCHMARKS.md) for methodology, results, limitations,
and reproduction commands.

### Regenerate benchmark data

From `frontend/`, regenerate the checked-in TypeScript dataset after updating
the archived JMH JSON results:

```bash
node scripts/generate-benchmark-data.mjs
```

Expected output for the current archived dataset:

```text
Generated 36 configurations from 360 measurement observations.
```

Regeneration transforms archived measurements; it does not rerun JMH.
Commit the generated data together with intentional source data changes, and
verify the production build and ESLint after regeneration.

Raw sources: [matrix-results.json](../benchmarks/results/matrix-results.json) and [aes-results.json](../benchmarks/results/aes-results.json).

### Benchmark data flow

```text
Archived JMH JSON (benchmarks/results/)
    -> scripts/generate-benchmark-data.mjs
    -> src/data/benchmarkResults.ts
    -> BenchmarksPage / ComparisonChart (Recharts)
    -> summary cards, matrix and AES charts, amortization and allocation analysis
```

This static dataset is bundled with the frontend. No REST request or
database connection is required to render the benchmark page.

## Backend API Integration

The shared Axios instance uses `/api/v1`, a 10-second timeout, and an `Accept: application/json` header. Vite proxies `/api` to `http://127.0.0.1:8080`, preserving the path. Production hosting will require a separate reverse proxy configuration.

The twelve typed wrappers cover all twelve REST operations. The four
[job contracts](../docs/ASYNC_JOBS.md#5-rest-api-contracts) use
[jobApi](src/api/jobApi.ts), [typed responses](src/types/jobs.ts) and the
shared Axios client with abort signals.

| Method | Endpoint (relative to `/api/v1`) | Wrapper | Access |
|---|---|---|---|
| GET | `/status` | `getStatus` | Public |
| POST | `/auth/register` | `register` | Public |
| POST | `/auth/login` | `login` | Public |
| GET | `/users/me` | `getProfile` | Bearer |
| POST | `/crypto/encrypt` | `encrypt` | Bearer |
| POST | `/crypto/decrypt` | `decrypt` | Bearer |
| GET | `/crypto/operations` | `getOperationHistory` | Bearer |
| GET | `/crypto/statistics` | `getOperationStatistics` | Bearer |
| POST | `/jobs/matrix` | `submitMatrixJob` | Bearer |
| GET | `/jobs` | `getJobs` | Bearer |
| GET | `/jobs/{jobId}` | `getJob` | Bearer |
| POST | `/jobs/{jobId}/cancel` | `cancelQueuedJob` | Bearer |

The nine protected wrappers accept a token explicitly. The authentication provider manages the session and handles current-token 401 responses. All twelve endpoint wrappers are connected to the UI. Encryption and decryption wrappers accept optional abort signals, as do the dashboard statistics and history wrappers. TypeScript types do not validate runtime response bodies. `normalizeApiError` normalizes backend JSON errors, HTTP failures, network failures and timeouts. Never log credentials, tokens or cryptographic inputs.

The homepage checks application liveness on mount and on manual retry, and aborts outstanding status requests during cleanup. It does not continuously poll or check database readiness.

### Request body limits and recovery

The server counts the entire serialized JSON body, including whitespace
and escapes. Registration and login allow **4,096 bytes** each. Encryption
and decryption allow **393,216 bytes** each. Browser validation helps users
correct individual fields. The server enforces the [body and workload limits](../README.md#json-request-body-limits)
independently. Job submissions keep their [own 4,096-byte limit](../docs/ASYNC_JOBS.md#83-request-body-limits).

For an application 413, [normalizeApiError](src/api/errors.ts) preserves
`REQUEST_TOO_LARGE` and the public message “The request body exceeds the allowed size.”
Explicit media or encoding rejection uses 415 `UNSUPPORTED_REQUEST_MEDIA_TYPE`.
A proxy may return a different format. For a non-JSON 413 the fallback is
“The request failed with HTTP status 413.” The UI does not display the
proxy diagnostic.

After a 413, `CryptoForm` keeps the authenticated session, restores the
controls and shows no success or new result. Review the input, correct it
and submit again. The [tested interactions](#step-65-request-size-compatibility-tests)
sent no automatic POST retries. A 413 does not trigger the current-token
401 handler.

## Authentication

- Registration and login forms with client-side validation and backend error feedback.
- React authentication context, provider, and `useAuth` hook.
- In-memory JWT session and user profile loaded through `GET /api/v1/users/me` after login.
- Protected routes for dashboard, encryption, decryption, history and jobs; public home and benchmarks.
- Authentication-aware navigation, logout, and landing-page action.
- Session expiry timer with focus and visibility checks; Axios response interceptor clears a session only when HTTP 401 rejects its current bearer token.
- No access token or password persistence in local or session storage by the application.

Reloading the SPA requires signing in again. Logout clears only the frontend session; it does not revoke server-issued tokens. There is no refresh token flow. In-memory storage limits persistence but does not prevent XSS. Frontend route guards are a user-interface control; Spring Security independently enforces API authorization.

Registration requires a username of 3–64 ASCII letters, digits, or underscores,
a password of at least 15 Unicode code points and at most 72 UTF-8 bytes,
and matching confirmation. The frontend rejects null characters in registration
passwords. The backend remains authoritative for validation and credentials.
Sign-in retrieves the user profile before establishing a session and redirects
to the dashboard. The expiry deadline uses the login response `expiresIn`.

### Authentication request size recovery

A [body-size rejection](#request-body-limits-and-recovery) leaves the user
on the registration or login page, anonymous and able to edit the form.
No profile lookup or success redirect follows the error. Check the request
size before submitting again. Waiting alone cannot reduce the body size.
This differs from temporary password capacity exhaustion.

### Authentication capacity recovery

Both public authentication POSTs can receive
[HTTP 503 with `AUTH_SERVICE_UNAVAILABLE`](../README.md#authentication-api-contract)
when the [shared password budget](../docs/CONCURRENCY.md#step-64-password-work-admission)
is full. The existing [error normalizer](src/api/errors.ts) preserves the
backend code and public message. [AuthForm](src/components/AuthForm.tsx)
displays that message and re-enables the controls. The user can submit
again later. The [Job read retry policy](#controlled-polling-and-expiration)
does not apply to these POSTs. Step 6.4 added frontend tests only and
changed no production frontend code.

## Build and Verification

```bash
npm run build
npm run lint
```

The production build is generated in `dist/`. Both `node_modules/` and `dist/` are ignored by Git.

To inspect the actual production build locally (instead of serving development modules),
run the preview command from `frontend/` after building:

```bash
npm run preview -- --host 127.0.0.1 --port 4173 --strictPort
```

On Windows PowerShell use `npm.cmd run preview -- --host 127.0.0.1 --port 4173 --strictPort`.
Open http://127.0.0.1:4173/. For local API integration, keep MariaDB and Spring Boot
running separately and verify the status endpoint returns HTTP 200 through the proxy.
Vite preview is intended for local testing, not deployment. To verify code splitting,
open DevTools Network, select JS, disable cache, refresh the homepage, and then
navigate to Benchmarks using an in-app link. Check the entry request, then the
on-demand benchmark and chart requests. Test the route fallback with slow-network
emulation, then restore normal throttling.

Step 6.5.6 passed **330 Vitest tests in 17 files**, including 31 in
`AuthIntegration.test.tsx` and 33 in `CryptoForm.test.tsx`. Step 6.5 added
or updated frontend tests without modifying production frontend source.
See the [focused commands](../docs/TESTING.md#frontend).

Step 6.4.6 passed 325 Vitest cases in 17 files, including the two
[authentication recovery cases](#step-64-overload-compatibility-tests).

Step 6.3 passed 323 Vitest tests across 17 files, including 84 new
API and hook cases and 47 new component and page cases. Run the
[focused checks](../docs/TESTING.md#frontend) from this directory.

The initial routing checks covered nine scenarios, including the not-found
page. Tailwind CSS and Lucide icons rendered locally. The post-merge
routing dependency installation, build and lint passed. The earlier API
integration also passed build and lint.

### Frontend unit testing with Vitest

Vitest 5.1.2 and V8 coverage 5.1.2 are installed as development dependencies.
Initially, Step 5.2 scoped Vitest to Node utility tests and coverage of
`src/utils/`. Step 5.3 discovers both `.test.ts` and `.test.tsx` files.
Neither the utility suite nor the jsdom/MSW component suite requires a
running backend, database, real browser or Vite development server.

From `frontend/`:

```bash
npm ci
npm test
npm run test:coverage
npm run build
npm run lint
```

On Windows PowerShell:

```powershell
npm.cmd ci
npm.cmd test
npm.cmd run test:coverage
Start-Process (Resolve-Path coverage/index.html).Path
npm.cmd run build
npm.cmd run lint
```

| Script | Purpose |
|---|---|
| `npm test` | Run the test suite once |
| `npm run test:watch` | Interactive watch mode |
| `npm run test:coverage` | Run the suite with V8 coverage |

#### Utility test coverage baseline

| Source | Passing tests | Statements | Branches | Functions | Lines |
|---|---:|---:|---:|---:|---:|
| `encoding.ts` | 31 | 100% | 100% | 100% | 100% |
| `cryptoValidation.ts` | 34 | 100% | 100% | 100% | 100% |
| `formatters.ts` | 20 | 100% | 100% | 100% | 100% |
| **All tested utilities** | **85** | **100%** | **100%** | **100%** | **100%** |

The final local run reported 3 passing test files, 85/85 passing tests,
263 ms total duration, and every coverage metric at 100% for these three
utility modules. Production build and ESLint were reported successful.
The 263 ms duration is one unit test execution, not an application
performance benchmark.

- Encoding: arbitrary binary round trips across all 256 byte values,
  valid padded/unpadded Base64, noncanonical and malformed Base64, UTF-8
  byte lengths, Chinese text and emoji, BOM preservation, invalid Unicode
  and invalid UTF-8.
- Crypto validation: 16-byte key, required plaintext up to 65,536 UTF-8
  bytes, payload bounds of 28–65,564 bytes, including the same Base64
  length for distinct decoded sizes, optional AAD up to 4,096 UTF-8 bytes,
  and secure-context key generation. Tests use synthetic payloads and a
  deterministic mock of `window.crypto.getRandomValues`; they do not test
  actual AES-GCM encryption, browser entropy or cryptographic security.
  Mocked browser globals are restored after each key generation test.
- Formatting: numeric grouping, valid and invalid timestamps, equivalent
  offset timestamps, percentage rounding and zero denominators.

| Coverage report | Purpose |
|---|---|
| `coverage/index.html` | Interactive HTML report |
| `coverage/coverage-final.json` | Machine-readable detailed coverage |
| `coverage/lcov.info` | LCOV data; uploaded by CI |

The coverage command is configured to produce text, HTML, JSON and LCOV.
`coverage/` and `.vitest/` are ignored by Git and ESLint. Git ignore rules
for the three report paths were verified. This historical Step 5.2
configuration did not enforce thresholds; Step 5.6 enforces them
across the expanded frontend coverage scope.

This historical baseline is limited to `src/utils/`. PR #46 merged
Step 5.2 as `61b5575`. All 85 utility tests continue to pass and all
four utility coverage metrics remain at 100% in Step 5.3.

### Frontend component and integration testing

The React plugin is enabled in the standalone Vitest configuration.
The default environment remains Node for utility tests; component test files
opt into jsdom, configured with the synthetic origin
`http://cryptoflow.test/`. Test discovery includes TypeScript `.test.ts`
and `.test.tsx` files. Shared setup loads jest-dom matchers, cleans up rendered
components after each test, and starts, resets and closes the MSW server.
MSW v3 handlers use the `msw/http` entry point and strict unhandled-frame
checking (`onUnhandledFrame: 'error'`).

React Testing Library and user-event exercise real React components, hooks,
utilities and Axios requests. MSW supplies controlled HTTP responses rather
than requiring a running Spring Boot service or MariaDB instance. The
authentication suite and the Crypto request-size recovery scenarios use
the real `AuthProvider` with `MemoryRouter`. Other component scenarios use
authenticated context fixtures where appropriate. Test tokens and
payloads are synthetic, not real JWTs or AES-GCM results. Dashboard chart
rendering is mocked while the real distribution calculation and chart-data
selection are exercised. Responsive DOM content is checked, but native
layout, actual clipboard permissions, browser rendering and real backend
authorization are not established by these mocked tests. The Step 6.3
JobsPage suite uses real hooks with local MSW handlers to exercise stale
reads, server-confirmed cancellation, dispatch conflicts and session changes.
Hook tests use controlled promises and timers. The following table preserves
the eight-file Step 5.3 inventory.

| Test file (relative to `frontend/src/`) | Passing tests |
|---|---:|
| `utils/encoding.test.ts` | 31 |
| `utils/cryptoValidation.test.ts` | 34 |
| `utils/formatters.test.ts` | 20 |
| `components/BackendStatus.test.tsx` | 8 |
| `components/AuthIntegration.test.tsx` | 27 |
| `components/crypto/CryptoForm.test.tsx` | 30 |
| `pages/DashboardPage.test.tsx` | 16 |
| `pages/HistoryPage.test.tsx` | 26 |
| **Total (8 files)** | **192** |

The five component/integration suites contribute 107 tests; all 85
utility tests continue to pass. Step 5.4 regression reconfirmed the 192
Vitest tests and added 75 real-browser Playwright tests. Together with the
251 backend JUnit tests, 518 tests passed across three separate suites,
not one combined runner.

- Backend status: loading, connected/unexpected responses, error mapping,
  retry and request cleanup.
- Authentication: registration validation and errors, login/profile
  requests, protected-route behavior, in-memory session management,
  logout, current-token versus other-token HTTP 401 behavior, and
  expiry checks on focus/visibility events.
- Encryption/decryption: real form and API integration, UTF-8/Base64
  request preparation, Bearer headers, test key generation and visibility,
  binary decryption fallback, input validation, error display,
  duplicate-submit prevention, stale-result clearing, clipboard and
  navigation cleanup.
- Dashboard: statistics and recent activity, API parameters and headers,
  distribution percentages and positive chart segments, empty/loading/error
  states, refresh/retry, unmount cancellation signals and session changes.
- Operation history: desktop table and mobile card data, independent
  statistics/history states, server-side pagination and page-size reset,
  maximum accessible page, out-of-range and empty-state recovery, request
  efficiency, refresh/retry, unmount cancellation signals and session reset.

#### Step 6.5 request size compatibility tests

[AuthIntegration.test.tsx](src/components/AuthIntegration.test.tsx) grew
from 29 to 31 cases. The registration and login scenarios retained 503
coverage and added 413 responses through MSW. Each checked the exact
message, unchanged route, anonymous state, enabled controls and zero
profile requests. One POST had been sent after the error settled and
after focus moved. Explicit resubmission sent the second POST. Successful
registration redirected to `/login?registered=1` while still anonymous.
Successful login loaded one profile and reached `/dashboard`.

[CryptoForm.test.tsx](src/components/crypto/CryptoForm.test.tsx) grew
from 30 to 33 cases. Encryption and decryption each retained the session
and showed no result after a 413. Controls became usable again. Clearing
the optional AAD left the POST count at one. The next submit sent exactly
one additional POST, cleared the error and displayed the expected result.
The third case checked the non-JSON proxy fallback. MSW supplied these
responses to valid client-side inputs. The [embedded HTTP tests](../docs/TESTING.md#request-size-and-workload-verification)
checked the server's actual byte limits.

#### Step 6.4 overload compatibility tests

[AuthIntegration.test.tsx](src/components/AuthIntegration.test.tsx)
grew from 27 to 29 cases. The two MSW scenarios cover registration and
login separately with the real provider, form and Axios client. Each
checks the exact safe message, unchanged route, anonymous session and
enabled controls after a 503. The POST count stayed at one after the
mock recovered and focus moved. No profile request or automatic retry
occurred during that interaction.

A second explicit submission produced the second POST. Registration
returned the user to `/login?registered=1` while still anonymous. Login
loaded the profile once and reached `/dashboard` with a session.
The [backend tests](../docs/TESTING.md#resource-management-verification)
exercise real password saturation separately.

#### Expanded frontend coverage baseline

Step 5.3 broadens the V8 coverage scope to `src/**/*.{ts,tsx}`, excluding
test/spec files, `src/test/**`, `src/types/**`, and `src/data/**`.
The Step 5.3 V8 report showed the following results.

| Scope | Statements | Branches | Functions | Lines |
|---|---:|---:|---:|---:|
| **All included frontend source** | **75.35%** | **76.98%** | **62.84%** | **75.53%** |
| `src/api` | 96.42% | 94.11% | 100% | 96.42% |
| `src/components` (direct files) | 79.56% | 90.62% | 57.14% | 79.12% |
| `src/components/crypto` | 96.66% | 89.47% | 100% | 96.62% |
| `src/components/dashboard` | 100% | 100% | 100% | 100% |
| `src/components/history` | 96.29% | 94.44% | 100% | 96.29% |
| `src/contexts` | 97.36% | 90.32% | 100% | 97.36% |
| `src/hooks` | 96.66% | 77.77% | 100% | 96.36% |
| `src/pages` | 26.12% | 43% | 27.27% | 26.85% |
| `src/routes` | 20% | 100% | 10% | 21.05% |
| `src/utils` | 100% | 100% | 100% | 100% |

DashboardPage, EncryptPage, DecryptPage, ProtectedRoute, the dashboard
components and all three utility modules recorded 100% for the four
reported metrics. HistoryPage recorded 91.3% statement/line, 93.93% branch
and 100% function coverage. App/entry-point composition, public pages
(including the benchmark dashboard), layouts and some navigation
components remain outside direct Vitest coverage. Playwright exercises
selected browser routes and layouts separately; its execution is not
instrumented by the V8 report. Coverage is not proof of correctness,
security or complete browser behavior. The broader
scope is not directly comparable with Step 5.2's utility-only baseline.

Step 5.3 local verification recorded 192/192 frontend tests passing,
production build and ESLint reported passing after a TypeScript test
fix, V8 report generated, and tracked Git differences checked with no
whitespace errors. Coverage output, dependencies, production build
artifacts and `.env` are ignored and not tracked. The reported changes
are limited to frontend development dependencies, Vitest configuration
and test files; no backend, Maven or archived benchmark changes were
reported. Step 5.3 PR #48 was squash-merged as `1c79fca`; post-merge
regression and branch cleanup were reported successful. Step 5.4 final
verification reconfirmed the 192 tests and the same V8 coverage values.
Step 5.6 enforces global coverage thresholds in the existing coverage command; CI also verifies nonempty report files.

To run one component suite:

```powershell
npm.cmd test -- src/pages/HistoryPage.test.tsx
```

On Linux/macOS, use `npm test -- src/pages/HistoryPage.test.tsx`. To run
all tests and generate reports, follow the commands in
[Frontend unit testing with Vitest](#frontend-unit-testing-with-vitest)
above.

### Browser End-to-End Testing (Playwright)

Step 5.4 installs `@playwright/test` 1.66.1 and Chromium. Unlike the
Vitest/jsdom/MSW suites, these tests use an actual Chromium browser,
the React application, the real Spring Boot HTTP API, JWT authentication,
Flyway migrations and MariaDB persistence. API requests used to seed
synthetic users/operations also go through the real backend.

Step 6.5.6 passed all 87 existing Chromium tests in eight specs with no
skips, retries or flaky outcomes. No new Playwright case exercised 413.
The [MSW scenarios](#step-65-request-size-compatibility-tests) cover UI recovery.

Step 6.4.6 passed the same 87 tests in eight specs as Step 6.3, with
zero skips or retries in the [isolated browser run](../docs/TESTING.md#isolated-browser-e2e).
The jobs helper supports real submissions and owner checks. Fast jobs can finish before
the first read. Playwright did not force a successful queued cancellation
race. Backend and MSW tests provide the controlled cancellation coverage.

| Spec (relative to `frontend/e2e/`) | Passing tests | Verification |
|---|---:|---|
| `smoke.spec.ts` | 2 | Status API via proxy and homepage connectivity |
| `public-routes.spec.ts` | 22 | Public navigation, static benchmarks, not-found route, protected routes and unauthenticated API rejection |
| `authentication.spec.ts` | 14 | Registration validation, duplicate username, login/profile, JWT header, SPA redirects, logout, reload and browser storage |
| `crypto.spec.ts` | 16 | Key generation/visibility, ASCII and Unicode round trips, distinct nonce samples, input rejection, wrong key/AAD, tampering, form cleanup and statistics |
| `dashboard-history.spec.ts` | 12 | Empty/populated views, distribution, latest five operations, server-side pagination, page size reset, refresh and metadata scope |
| `user-isolation.spec.ts` | 6 | Per-user statistics and history, pagination, account switching, separate browser contexts and operation ownership |
| `jobs.spec.ts` | 3 | Workspace, both matrix types, results, filtering, pagination, refresh, logout and foreign-job isolation |
| `responsive.spec.ts` | 12 | Navigation, session preservation, overflow, cards/table and four Matrix Jobs viewports including 320 CSS pixels |
| **Total (8 files)** | **87** | **Passed locally** |

| Automated suite | Tests passing in the Phase 5 regression |
|---|---:|
| Backend JUnit / Spring Boot / Testcontainers | 251 |
| Frontend Vitest utility unit tests | 85 |
| Frontend Vitest component integration tests | 107 |
| Playwright browser E2E | 75 |
| **Total across separate suites** | **518** |

Shared helpers in `frontend/e2e/helpers/` generate unique synthetic
accounts, sign in through the browser, verify HTTP responses and real
Bearer authorization, exercise encryption/decryption and prepare metadata
through the APIs. Tests use fresh users to keep assertions independent
of previous runs. Failed decryptions are checked not to increase the
successful-operation counts. Sharing the correct key, payload and AAD
allows decryption by another authenticated user by design; operation
records still belong to the authenticated caller. Test credentials are
not real user credentials.

The Playwright configuration runs Chromium with one worker and a separate
Vite development server/proxy on port 5174, targeting the E2E backend on
8081. The backend and database must already be running. The runner starts
and stops its Vite server. A dedicated Compose project (`cryptoflow-e2e`)
hosts the separate MariaDB database `cryptoflow_e2e` on port 3307 using
its own named volume. No development database is used by the E2E stack.
The normal development services use 5173, 8080 and 3306; the backend
JUnit integration tests use separate Testcontainers databases.

Phase 5 local verification reported the full 75-test Playwright suite,
192 Vitest tests, 251 JUnit tests, locked dependency installation, benchmark
data regeneration (36 configurations / 360 observations), production build,
ESLint, and Git whitespace and artifact tracking checks passing. The V8
coverage baseline remains 75.35% statements, 76.98% branches, 62.84% functions
and 75.53% lines; utility coverage remains 100%. The E2E suite is separate
from V8 coverage. The previously reported JaCoCo baseline is documented
in the [root README](../README.md#backend-code-coverage-jacoco); no new JaCoCo percentages or timing measurements are
claimed in Step 5.4.

Scope limits: Chromium desktop viewport emulation is not physical-device,
touch or Firefox/WebKit validation. Two distinct generated keys or nonce
samples do not establish cryptographic randomness. Browser logout clears
the in-memory session, not a server-side JWT revocation mechanism. Actual
token expiration is not a timed E2E test; related expiry and 401 behavior
is covered separately by earlier backend/component tests. API response
metadata checks are not a database or log audit. No comprehensive
penetration, performance load, concurrency, or network-failure race-condition
testing is claimed. The suite runs in CI as a required check independent of JaCoCo and Vitest coverage.

Generated reports, traces, screenshots, test results and `.env.e2e`
are kept out of Git; failure artifacts may contain synthetic credentials
and test data, so do not publish them indiscriminately. Synthetic accounts
and operations accumulate in the dedicated E2E database across runs.
Use only disposable test data.

#### Execute the browser tests

Set up the isolated database and Spring Boot process using the
[main README E2E environment instructions](../README.md#run-playwright-e2e-tests).
From `frontend/` (PowerShell):

```powershell
npm.cmd ci
npx.cmd playwright install chromium
npm.cmd run test:e2e
npm.cmd run test:e2e -- jobs.spec.ts public-routes.spec.ts responsive.spec.ts
npm.cmd run test:e2e -- crypto.spec.ts
npm.cmd run test:e2e:headed
npm.cmd run test:e2e:ui
npx.cmd playwright show-report
```

Run the first complete suite command for the 87-test regression. The
remaining commands are optional focused/debug runs and report inspection.
Use `npm` and `npx` without `.cmd` on Linux/macOS. The HTML report is under
`frontend/playwright-report/`; Playwright artifacts for failed tests are
under `frontend/test-results/`. Neither is a source-controlled deliverable.

The E2E TypeScript files are checked by the Node TypeScript configuration
during the production build; local relative imports between E2E helpers
use explicit `.ts` extensions. Authentication helpers wait for the correct
form heading before entering credentials after SPA navigation, avoiding
a race with route-based lazy loading.

### Continuous Integration (GitHub Actions)

Step 5.5 defines the `CryptoFlow CI` workflow in
`.github/workflows/ci.yml` at the repository root.

- **Events:** pushes to `main`, pull requests targeting `main`, and
  manual dispatch (available after the workflow is present on the default
  branch). The pull-request workflow runs against the PR merge reference.
- **Runner:** each job uses an independent GitHub-hosted Ubuntu 24.04
  environment. Jobs can run in parallel; no job depends on another job's
  application processes or database.
- **Runtime:** Eclipse Temurin Java 21, Maven Wrapper and Node.js
  26.15.0, with locked frontend dependencies.
- **Actions:** `actions/checkout@v7`, `actions/setup-java@v6`,
  `actions/setup-node@v7`, and `actions/upload-artifact@v7`.
  Maven and npm dependency caches are configured; npm still installs
  dependencies using `npm ci`. Major-version action tags are not
  immutable commit pins.
- **Workflow permissions:** read-only repository contents, checkout
  credentials not persisted, and concurrency grouped by Git reference
  with older in-progress runs cancelled when superseded.

```text
Push to main / Pull request to main / Manual dispatch
    |
    +-- Backend Tests (Maven test discovery)
    |     Maven clean verify -> JUnit / Testcontainers -> JaCoCo report/check
    |     -> verify nonempty coverage files
    |
    +-- Frontend Checks (Vitest discovery)
    |     npm ci -> generate benchmark dataset -> compare tracked dataset
    |     -> Vitest/V8 coverage thresholds -> verify nonempty coverage files
    |     -> TypeScript/Vite production build -> ESLint
    |
    +-- Playwright E2E Tests (Playwright discovery)
          npm ci -> install Chromium and Linux dependencies
          -> build Spring Boot JAR -> generate disposable credentials
          -> isolated Compose MariaDB -> Spring Boot readiness
          -> Playwright / Vite -> HTML report -> cleanup
```

| Job | Commands / verification | Timeout |
|---|---|---:|
| Backend Tests | `bash ./mvnw --batch-mode --no-transfer-progress clean verify`; JaCoCo report/check and coverage-file verification; no development database required | 20 min |
| Frontend Checks | `npm ci`, regenerate benchmark data and check `git diff --exit-code -- src/data/benchmarkResults.ts`, `npm run test:coverage` with thresholds, coverage-file verification, `npm run build`, `npm run lint` from `frontend/` | 15 min |
| Playwright E2E Tests | Install Chromium with `npx playwright install --with-deps chromium`; build application using Maven `-DskipTests clean package`; run `npm run test:e2e` against dedicated services | 25 min |

#### Isolated E2E job lifecycle

The E2E job uses the same checked-in `compose.e2e.yaml`,
`e2e/application.properties`, `frontend/vite.e2e.config.ts` and
`frontend/playwright.config.ts` as the local E2E workflow.
It creates random, job-scoped Base64 credentials for
`E2E_MARIADB_PASSWORD`, `E2E_MARIADB_ROOT_PASSWORD` and
`E2E_JWT_SECRET_BASE64` via OpenSSL. Values are masked in runner logs
and written to an ignored `.env.e2e` with restricted permissions and
to `GITHUB_ENV` for the remaining job steps. No production secrets or
local development credentials are required.

Docker Compose creates the `cryptoflow-e2e` project and polls database
health. The job starts the repackaged Spring Boot JAR in the background
and polls the HTTP status endpoint on port 8081 until it responds
successfully; a process-exit check and bounded retry loop prevent
waiting indefinitely. Playwright starts its own Vite server on 5174,
which proxies API requests to port 8081. The MariaDB database
`cryptoflow_e2e` listens through host port 3307. Playwright uses
Chromium with one worker and real backend requests. The frontend CI
job uses MSW/jsdom instead and does not depend on this database.

Cleanup is scheduled with the `always()` condition, including after a
test failure. It stops the background JVM, removes the disposable
Compose project and database volume, and removes the temporary
environment file. Volume deletion in the CI runner is intentional;
do not use this destructive cleanup command against a persistent
local development database.

#### Test reports and diagnostics

Open the repository's [Actions tab](https://github.com/bagpiper1458/cryptoflow/actions),
select the workflow run, inspect the individual job logs, and download
artifacts from the run summary. The workflow uses 14-day artifact retention.

| Artifact | Path in its runner | Upload condition |
|---|---|---|
| `backend-test-reports` | `target/surefire-reports/` | Unless cancelled, if files exist |
| `backend-coverage` | `target/site/jacoco/` | Unless cancelled, if files exist |
| `frontend-coverage` | `frontend/coverage/` | Unless cancelled, if files exist |
| `playwright-report` | `frontend/playwright-report/` | Unless cancelled, if files exist |
| `playwright-failure-artifacts` | `frontend/test-results/` | E2E job failure, if files exist |
| `e2e-backend-log` | Runner temp directory, `cryptoflow-e2e.log` | E2E job failure, if file exists |

The HTML coverage and Playwright reports can be inspected after
downloading and extracting the respective artifacts. Traces and
screenshots may contain disposable test credentials and other test
data. Log masking is not general artifact sanitization; do not
include real secrets, production data, or blindly publish failure
artifacts. Reports are not committed to Git.

#### Reported CI verification

The first PR-triggered backend/frontend run passed both jobs, with
reported durations of about one minute and 37 seconds respectively.
After adding the E2E job and fixing its YAML indentation, the three-job
PR run passed:

| Job | Tests | Reported result | Observed duration |
|---|---:|---|---|
| Backend Tests | 251 | PASS | ~1 min |
| Frontend Checks | 192 | PASS | ~30 sec |
| Playwright E2E Tests | 75 | PASS | ~3 min |
| **Total** | **518** | **PASS** | Parallel jobs; durations are not additive |

A temporary `frontend/e2e/ci-failure-probe.spec.ts` deliberately
asserted an incorrect value after loading the real homepage.
The reported failure/recovery checklist passed all ten checks:
normal artifacts existed, the probe caused the E2E job to fail as
intended (75 normal tests plus one failing probe), the independent
backend/frontend checks still passed, failure artifacts and backend
logs were available, and E2E cleanup succeeded. Removing the probe
and pushing the fix restored all three jobs and the 75-test E2E
baseline. The temporary failure test is not part of the final suite.

The Phase 5 CI run covered 518 tests across three jobs. Running the same
tests in CI does not increase the project inventory. JaCoCo and V8
reports are generated independently; the previously documented
local coverage baselines are not claimed as new Linux CI coverage
measurements. E2E tests do not contribute to Vitest coverage.
Step 5.5 PR #52 was squash-merged as `f83740c`. Main-branch CI and
manual workflow dispatch were both reported successful; feature branches
were removed, and `main` was clean and synchronized with `origin/main`.
Step 5.6 adds enforced coverage thresholds, nonempty coverage-file
checks, and required PR status checks. No deployment/CD, comprehensive
security audit, or cross-browser/device certification is implemented
by this workflow alone.

See the [root CI documentation](../README.md#continuous-integration-github-actions)
for the complete project workflow and the [local E2E runbook](../README.md#run-playwright-e2e-tests)
for reproducing tests on a workstation.

### Frontend Coverage Quality Gates

Step 5.6 enforces coverage in addition to unit and component test success.

| Metric | Phase 5 | Step 6.3 local | Step 6.4 local | Step 6.5 local | Global minimum |
|---|---:|---:|---:|---:|---:|
| Statements | 75.35% | 88.24% | 88.24% | 88.24% | 70% |
| Branches | 76.98% | 86.56% | 86.56% | 86.56% | 70% |
| Functions | 62.84% | 81.36% | 81.36% | 81.36% | 60% |
| Lines | 75.53% | 88.20% | 88.20% | 88.20% | 70% |

All four gates passed. The [Step 6.5 V8 counters](../docs/TESTING.md#step-65-vitest-v8-results)
matched the [Step 6.4 V8 counters](../docs/TESTING.md#step-64-vitest-v8-results).

The existing `frontend/vitest.config.ts` retains test discovery,
Node/jsdom configuration, V8 provider, coverage include/exclude
patterns and text/HTML/JSON/LCOV reporters. The new configuration
inside `test.coverage` is:

```typescript
thresholds: {
  statements: 70,
  branches: 70,
  functions: 60,
  lines: 70,
  perFile: false,
  autoUpdate: false,
},
```

Thresholds apply globally to the existing frontend coverage scope,
not to each individual file. They do not auto-update. The figures above
are previous local measurements, not newly measured CI percentages.

#### Local verification

From `frontend/` on Windows:

```powershell
npm.cmd run test:coverage
$LASTEXITCODE
Test-Path coverage/index.html
Test-Path coverage/coverage-final.json
Test-Path coverage/lcov.info
```

Expect 330 passing tests, exit code 0 and three nonempty report files.
The following diagnostic checks failure behavior without modifying tracked settings.

```powershell
npm.cmd run test:coverage -- --coverage.thresholds.statements=100 --coverage.thresholds.branches=100 --coverage.thresholds.functions=100 --coverage.thresholds.lines=100
$LASTEXITCODE
npm.cmd run test:coverage
$LASTEXITCODE
```

The temporary 100% override should fail even when all tests pass;
the subsequent run returns to the official defaults. Do not use
local CLI overrides to reduce or bypass CI thresholds. Ordinary
`npm.cmd test` runs tests without coverage. The production build,
ESLint and Playwright remain separate checks.

#### CI integration and enforcement

The Frontend Checks job continues to invoke `npm run test:coverage`,
and now executes `Verify frontend coverage files` immediately afterward.
It requires nonempty `coverage/index.html`, `coverage/coverage-final.json`
and `coverage/lcov.info` relative to the frontend working directory.
A missing or empty file fails the workflow. Build and lint follow if
previous steps pass. Existing report upload conditions and 14-day
retention remain unchanged; generated coverage files remain ignored.

A classic branch protection rule targets `main`, requiring pull
requests and the Backend Tests, Frontend Checks and Playwright E2E Tests
checks without mandatory human approval in this solo-maintainer workflow.
Both backend and frontend coverage failures independently blocked PR
merging, as reported. See
[Automated Quality Gates and Branch Protection](../README.md#automated-quality-gates-and-branch-protection)
for the complete protection policy and backend verification.

| Check | Reported result |
|---|---|
| Frontend gate verification and compatibility | 6/6 passed |
| Normal CI coverage and file checks | Passed; 192 frontend tests, build and ESLint |
| Temporary 100% frontend threshold probe | Frontend CI failed as intended |
| Branch protection | PR displayed Merging is blocked |
| Final recovery | PR #54 squash-merged as `6a75919`; official thresholds pass in final local regression |

These probes modify only feature-branch coverage settings, not the
application or functional tests. The Phase 5 regression covered 518 tests
across three separate suites. PR #54 was squash-merged as `6a75919`;
feature-branch cleanup and main synchronization were confirmed.

### Manual integration acceptance checks

With Vite and Spring Boot running, use a separate PowerShell terminal:

```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:5173/api/v1/status" -Method Get
```

Verify `CryptoFlow` / `UP`, the connected status in the browser, and HTTP 200 in DevTools Network. Stop Spring Boot only and click the refresh status button to verify the error state; restart Spring Boot and retry to verify recovery. A failed proxy request may return an HTTP gateway error rather than a network error; HTTP 502 was observed during dashboard recovery testing. The production-preview status request, connected state and refresh were reported passing in Step 4.10. The initial 502 with the backend unavailable was observed in the browser; dashboard and history stop-and-retry checks were previously reported successful. A dedicated automated homepage stop/restart recovery check is planned for Phase 5.

### Authentication verification

| Check | Reported result |
|---|---|
| Authentication manual checks | 19/19 passed (redirect verified in Step 4.10) |
| Unauthenticated access | 4/4 passed |
| Registration | 4/4 passed |
| Login and authenticated navigation | 5/5 passed (initially 4/5; resolved in Step 4.10) |
| Logout and browser storage | 4/4 passed |
| Simulated session expiry and rejected-token HTTP 401 | 2/2 passed |
| Temporary test code removal and normal login | Reported successful |
| Subsequent layout production build and ESLint (includes authentication code) | Passed |

The previously outstanding authenticated login/register redirect check was
reported passing during Step 4.10's production-preview navigation regression
using same-document browser history. Authentication manual acceptance is now
19/19; the later redirect check is also part of the 20/20 final frontend
regression checks. Direct URL entry or reload resets the in-memory session
and is not a valid way to test an authenticated redirect. The expiry check temporarily shortened the frontend session deadline; it did not wait for actual server-side JWT expiry. The HTTP 401 check used an intentionally invalid current session token against the real backend. Temporary test code was removed and normal login was reported successful.

With both services running, register a local test account, sign in, and use
in-app navigation. Check registration HTTP 201, duplicate registration HTTP 409,
invalid credentials HTTP 401, and login/profile HTTP 200 in DevTools Network.
Check logout, reload, and the absence of application credentials in Local Storage
and Session Storage. Do not share or log request bodies, passwords, or JWTs.

### Layout integration verification

| Check | Reported result |
|---|---|
| Public layout | 4/4 passed |
| Workspace layout | 6/6 passed |
| Authentication regression | 3/3 passed |
| Responsive design | 3/3 passed |
| Total manual layout checks | 16/16 passed |
| Production build | Passed (471 ms Vite build) |
| ESLint | Passed |

Verify public pages, authenticated sidebar navigation, active links, breadcrumbs, user name, and switching between public and workspace layouts without losing the session. Check logout, unauthenticated redirects, and reload behavior. With DevTools device emulation, check narrow, tablet, and desktop viewports around the layout breakpoint, including navigation and horizontal overflow. These manual checks are not a full physical-device or cross-browser test suite. Post-merge layout dependency installation, production build (381 ms), and ESLint were reported successful; npm audit reported zero vulnerabilities.

### Dashboard integration verification

| Check | Reported result |
|---|---|
| Dashboard rendering and empty state | 4/4 passed |
| API and data verification | 5/5 passed |
| Loading, error, and retry | 3/3 passed |
| Authentication and user isolation | 3/3 passed |
| Dashboard responsive design | 2/2 passed |
| Dashboard integration total | 17/17 passed |
| Dashboard production build | Passed (513 ms Vite build) |
| Dashboard ESLint | Passed |

The reported dashboard checks used real local AES-GCM API calls: four successful encryptions and two successful decryptions, yielding totals of 6/4/2, distribution percentages of 66.7%/33.3%, and five recent operations in newest-first order. A second test account displayed zero operations. Switching back restored the original account's data; logout prevented access. Stopping Spring Boot produced HTTP 502 through the Vite proxy; the dashboard displayed an error without logging out and recovered after the backend restarted and retry was selected. Responsive checks used browser device emulation. These checks are manual integration verification, not an automated suite or comprehensive security audit.

The dashboard build generated a 718.54 kB minified JavaScript chunk (218.86 kB gzip), up from 343.32 kB (110.72 kB gzip) after the layout merge. Dashboard PR #34 was squash-merged as `f88ee4f`; post-merge npm ci, Recharts 3.11.3, build (474 ms), ESLint and branch cleanup were verified, with zero vulnerabilities reported by npm audit. The post-merge dashboard bundle was 718.51 kB (218.85 kB gzip); Vite reported a chunk-size warning above 500 kB but completed successfully. Bundle analysis, lazy loading, and code splitting were subsequently completed in Step 4.10. The encryption/decryption build and ESLint were reported passing, but its exact bundle size and build duration were not supplied.

### Encryption and decryption integration verification

| Check | Reported result |
|---|---|
| Key generation and form rendering | 5/5 passed |
| Encryption and decryption round trip | 6/6 passed |
| Input validation and boundary testing | 7/7 passed |
| Cryptographic failure handling | 4/4 passed |
| State management and authentication | 4/4 passed |
| Dashboard and history integration | 2/2 passed |
| Encryption/decryption responsive design | 2/2 passed |
| Encryption/decryption integration total | 30/30 passed |
| Encryption/decryption production build | Passed (reported) |
| Encryption/decryption ESLint | Passed (reported) |

The reported 30 manual encryption/decryption checks cover ASCII and Unicode round trips (including Chinese and emoji), optional AAD, two distinct nonces for repeated identical inputs, key visibility and clipboard, invalid Base64 and key lengths, and empty inputs. Boundary checks cover 65,536-byte plaintext and 4,096-byte AAD, rejecting one byte above each limit; a 65,564-byte payload decrypts successfully, while a 65,565-byte payload is rejected even though both Base64 strings have 87,420 characters. Wrong keys, wrong AAD, tampered ciphertext and tampered tags return HTTP 400 with `DECRYPTION_FAILED` and do not increase successful-operation counts. Tests also cover duplicate submissions during an active request, stale results, navigation/logout cleanup, browser storage, protected routes, and dashboard refresh on return. The reported local scenario finishes with 17 successful operations (10 encryptions, 7 decryptions), with the latest five metadata records returned by the history API. Full history UI testing is recorded in the history milestone below. Responsive checks use browser emulation; these are not automated tests, a comprehensive security audit, or cross-browser/physical-device validation. Request cancellation is implemented; Step 5.3 verifies dashboard/history abort signals on unmount, while dedicated crypto cancellation and broader race-condition tests remain planned. Encryption/decryption PR #36 was squash-merged as `bb0a9ba`; the reported branch cleanup confirmed a clean `main` synchronized with `origin/main`. Post-merge build and lint output was not supplied separately.

### Operation history integration verification

| Check | Reported result |
|---|---|
| History rendering and API verification | 4/4 passed |
| Server-side pagination | 6/6 passed |
| History loading, error, and retry | 4/4 passed |
| History authentication and user isolation | 4/4 passed |
| History responsive design | 2/2 passed |
| History integration total | 20/20 passed |
| History production build | Passed (reported) |
| History ESLint | Passed (reported) |

The reported 20 manual history checks used the existing local backend. The primary test account had 17 successful operations (10 encryptions, 7 decryptions). With size 5, the four pages contain 5, 5, 5 and 2 records; size 10 yields 10 and 7; sizes 20, 50 and 100 each yield one page. Checks covered numbered and directional navigation, disabled boundary buttons, page-size reset, refresh preserving pagination, and no redundant statistics requests on page changes. API responses, metadata ordering, local timestamps, dashboard navigation and omission of sensitive fields were checked.

Slow-network emulation, stopping and restarting Spring Boot, and blocking each API independently in DevTools verified loading, error and recovery behavior. Retry reloads both endpoints. The second test account initially showed an empty history, then gained one successful encryption; the first account retained its 17 operations. Session switching, protected routes and page re-entry were checked. Responsive checks used browser device emulation and horizontal-overflow checks, not physical-device or cross-browser testing. These are reported manual checks, not a comprehensive security audit or automated test suite. Exact history build duration and bundle size were not supplied. History PR #38 was squash-merged as `d9c6835`; clean `main` and branch cleanup were confirmed. Separate post-merge build and lint output was not supplied.

### Benchmark dashboard integration verification

| Check | Reported result |
|---|---|
| Benchmark data integrity | 5/5 passed |
| Matrix performance visualization | 5/5 passed |
| Amortization analysis | 4/4 passed |
| AES and memory allocation analysis | 4/4 passed |
| Public access and methodology | 3/3 passed |
| Benchmark responsive design | 3/3 passed |
| Benchmark dashboard integration total | 24/24 passed |
| Benchmark data generation | 36 configurations / 360 observations (reported) |
| Benchmark dashboard production build | Passed (reported) |
| Benchmark dashboard ESLint | Passed (reported) |

All 24 manual benchmark dashboard checks were reported successful, including
archived-data verification, tooltip and legend behavior, crossover and speedup
calculations, interpretation of experimental AES results and allocation metrics,
public access without authentication, rendering with the backend stopped,
methodology and browser viewport checks at 1440, 768 and 390 CSS pixels.
These are manual browser checks, not automated frontend test coverage,
a new JMH measurement run, or cross-browser/physical-device certification.
The benchmark dashboard PR #40 was squash-merged as `36160ff`.
Post-merge benchmark data generation, production build (495 ms Vite build),
ESLint and clean branch cleanup were confirmed. The baseline entry chunk was
854.67 kB minified (252.89 kB gzip); CSS was 24.31 kB (5.28 kB gzip).
Vite warned that a chunk exceeded 500 kB. This is the pre-optimization baseline.

### Final frontend optimization and integration verification

| Check | Reported result |
|---|---|
| Lazy loading verification | 3/3 passed |
| Public routes and authentication | 5/5 passed |
| Workspace functionality | 6/6 passed |
| Navigation and session management | 4/4 passed |
| Responsive design (final regression) | 2/2 passed |
| Final frontend integration total | 20/20 passed |
| Optimization production build | Passed (422 ms Vite build) |
| Optimization ESLint | Passed |
| Default chunk-size warning | Absent |

All 20 final manual acceptance checks were reported passing against the
production build served by Vite preview on port 4173. The checks covered
initial and on-demand JS requests, loading fallback under throttling, public
routes, real local registration/login/profile and status APIs, protected
routes, encryption/decryption round trip and rejection of incorrect AAD,
paginated history and consistent statistics, navigation across layouts,
authenticated redirects, reload/logout behavior and browser storage, and
responsive layouts at desktop/tablet/mobile viewport sizes. The earlier
authentication redirect check was resolved in this milestone. These are
manual regression scenarios, not an automated test suite, load benchmark,
security audit or comprehensive device/browser compatibility certification.
No new formal JMH measurements were conducted during frontend optimization.
Optimization PR #42 was squash-merged as `a09f1db`. Post-merge verification
on `main` confirmed `npm ci` (237 packages installed, zero vulnerabilities
reported by npm audit), regeneration of 36 configurations from 360 primary
measurement observations, production build (513 ms Vite build), ESLint, and
branch cleanup. The post-merge entry chunk was 341.08 kB minified / 110.77 kB
gzip, and the largest emitted JS chunk remained 357.95 kB minified; the
default 500 kB warning was absent.

### Testing scope

The [Step 6.5 local regression](../docs/TESTING.md#phase-65-local-verification)
on 2026-12-29 (UTC+08:00) passed **1,186 distinct cases** across 769
backend, 330 Vitest and 87 Chromium tests. All six gates passed.

#### Step 6.4 verification history

The [Step 6.4 local regression](../docs/TESTING.md#phase-64-local-verification)
on 2026-12-28 (UTC+08:00) passed **1,097 distinct cases** across 685
backend, 325 Vitest and 87 Chromium tests. All six gates passed.

#### Step 6.3 verification history

The [Step 6.3 local regression](../docs/TESTING.md#phase-63-local-verification)
on 2026-12-27 (UTC+08:00) passed **1,068 distinct cases** across 658 backend,
323 Vitest and 87 Chromium tests. All six gates passed. Local results are
independent of PR checks.

#### Phase 6.2 verification history

The [Step 6.2 local regression](../docs/TESTING.md#phase-62-local-verification)
on 2026-12-25 reran all three layers. **831 distinct tests passed** across
564 backend cases, 192 Vitest cases in eight files and 75 Chromium cases
in seven Playwright specs. The production build and ESLint passed. V8
reproduced 75.35% statements, 76.98% branches, 62.84% functions and 75.53%
lines. Those browser runs predated the Matrix Jobs UI.

#### Phase 6.1 verification history

The [Phase 6.1 local regression](../docs/TESTING.md#phase-61-local-verification)
on 2026-12-25 passed 324 backend tests, including [73 concurrency cases](../docs/CONCURRENCY.md).
The **591-test project inventory** includes the previously verified 192 Vitest
and 75 Playwright cases. Step 6.1.7 did not rerun those two suites.

#### Phase 5 verification history

Step 5.1 introduced JaCoCo backend coverage reporting in the root Maven
project (PR #44, `0737d2c`). All 251 existing backend tests still passed,
JMH profile compatibility passed, and post-merge coverage remained unchanged.
JaCoCo does not measure React or TypeScript coverage. Step 5.2 added 85
passing Vitest utility tests (PR #46, `61b5575`). Step 5.3 adds 107
component integration tests and the expanded frontend coverage baseline
documented above (PR #48, `1c79fca`). Step 5.4 adds 75 real-browser
Playwright tests; reported final regression confirms 518 passing automated
tests (251 backend, 192 Vitest, 75 Playwright) across separate suites.
Step 5.4 was squash-merged in PR #50 as `968993c`; branch cleanup and
a clean, synchronized `main` were confirmed. Step 5.5 implements the
GitHub Actions pipeline; all three PR-triggered jobs passed, and the
intentional failure/recovery workflow was verified. PR #52 was
squash-merged as `f83740c`; main CI, manual dispatch and branch cleanup
were reported successful. Step 5.6 adds minimum-coverage gates,
required CI checks and protection of main. Both independent gate
failure probes blocked PR merging. Step 5.6 was squash-merged as PR #54
(`6a75919`), with branch cleanup and synchronization confirmed.

Step 5.7 final local verification on 2026-12-19 recorded 192 passing
Vitest tests in eight files (4.17 s), global V8 coverage of 75.35%
statements, 76.98% branches, 62.84% functions and 75.53% lines, and
successful TypeScript/Vite build (485 ms) and ESLint. The 75-test
Chromium E2E regression was reported passing. Together with 251
passing backend tests, the Phase 5 regression baseline was 518 tests
across three suites. The [Testing and Verification Guide](../docs/TESTING.md)
documents the reproduction workflow, coverage results, CI gates and
known limitations. Earlier JMH compatibility was verified; the final
smoke transcript was not supplied at the Phase 5 documentation handoff,
when PR verification and merge were still pending. See the
[Phase 6.1 JMH checks](../docs/TESTING.md#jmh-compatibility) for the later
local results. Deployment/CD remains planned.
See the [backend coverage baseline](../README.md#backend-code-coverage-jacoco)
for backend results and report-generation instructions.

## Development Status

- [x] React and TypeScript initialization
- [x] Vite build configuration
- [x] ESLint configuration
- [x] Landing page
- [x] Frontend architecture and routing
- [x] Tailwind CSS design tokens and Lucide React icons
- [x] Shared layout, navigation, and not-found page
- [x] Backend API client, typed wrappers and Vite proxy
- [x] Backend status component and shared error normalization
- [x] Production preview status and refresh acceptance checks
- [x] Backend unavailable status display and dashboard/history recovery verification
- [x] JWT authentication and protected routes
- [x] Registration, login, profile retrieval, and logout
- [x] Authentication-aware navigation and session expiry/401 handling
- [x] 19/19 manual authentication checks passed
- [x] Authenticated login/register redirect manually verified in Step 4.10
- [x] Separate public and authenticated workspace layouts
- [x] Responsive sidebar navigation, workspace header, and breadcrumbs
- [x] Layout production build, ESLint, and 16 manual integration checks
- [x] User dashboard with live personal statistics and recent activity
- [x] Recharts donut chart and empty state
- [x] Dashboard loading, error, refresh, retry and request cleanup
- [x] Dashboard production build, ESLint, and 17 manual integration checks
- [x] Bundle analysis and route-based code splitting
- [x] Route-level Suspense loading fallback and production-preview verification
- [x] Final manual regression (20/20 passed), production build, and ESLint
- [x] Encryption and decryption interface
- [x] Base64/UTF-8 utilities, input validation, and secure random key generation
- [x] Shared crypto form, result display, clipboard, and request cleanup
- [x] Encryption/decryption production build, ESLint, and 30 manual integration checks
- [x] Operation history and server-side pagination
- [x] History page size selection, responsive table and mobile records
- [x] History independent loading, error, empty, refresh and retry states
- [x] History production build, ESLint, and 20 manual integration checks
- [x] Performance benchmark dashboard
- [x] Archived JMH dataset generator and static public route
- [x] Matrix, AES, amortization, memory allocation and methodology visualizations
- [x] Benchmark dashboard production build, ESLint, and 24 manual integration checks
- [x] Optimization PR merge and post-merge verification (#42)
- [x] Step 5.2 — Frontend unit testing with Vitest and V8 coverage
- [x] Step 5.2 — 85/85 utility tests passed; 100% coverage of three utility modules
- [x] Step 5.2 — Production build, ESLint and coverage artifact ignore rules verified
- [x] Step 5.2 — Pull request merge (#46, `61b5575`); utility regression passed in Step 5.3
- [x] Step 5.3 — React Testing Library and MSW component integration tests
- [x] Step 5.3 — 107 new integration tests; 192/192 total frontend tests passed
- [x] Step 5.3 — Expanded V8 coverage baseline; utilities remain at 100%
- [x] Step 5.3 — Production build, ESLint and artifact ignore checks reported passing
- [x] Step 5.3 — Pull request merge and post-merge verification (#48, `1c79fca`)
- [x] Step 5.4.1–5.4.2 — Isolated E2E environment and Chromium smoke tests (2/2)
- [x] Step 5.4.3 — Public routes and backend connectivity (17/17)
- [x] Step 5.4.4 — Registration, login and session lifecycle (14/14)
- [x] Step 5.4.5 — AES-GCM encryption/decryption and failure handling (16/16)
- [x] Step 5.4.6 — Dashboard and server-side operation history (12/12)
- [x] Step 5.4.7 — User isolation and operation ownership (6/6)
- [x] Step 5.4.8 — Responsive browser viewport tests (8/8)
- [x] Step 5.4.9 — Final regression: 251 JUnit, 192 Vitest, 75 Playwright; build, lint and artifact checks
- [x] Step 5.4 — Pull request merge (#50, `968993c`) and branch cleanup
- [x] Step 5.5.1 — GitHub Actions workflow infrastructure and PR triggers
- [x] Step 5.5.2 — Backend CI: Maven verify, Testcontainers and JaCoCo
- [x] Step 5.5.3 — Frontend CI: Vitest/V8, benchmark data verification, build and ESLint
- [x] Step 5.5.4 — Isolated Playwright E2E CI: 75 passing tests
- [x] Step 5.5.5 — Failure detection, artifact retrieval, cleanup and recovery
- [x] Step 5.5.6 — PR #52 merge (`f83740c`), main CI, manual dispatch and branch cleanup
- [x] Step 5.6.1 — Quality-gate planning and coverage baseline verification
- [x] Step 5.6.2 — Backend JaCoCo coverage enforcement and compatibility (6/6)
- [x] Step 5.6.3 — Frontend Vitest coverage enforcement and compatibility (6/6)
- [x] Step 5.6.4 — CI quality-gate integration and coverage-file verification (6/6)
- [x] Step 5.6.5 — Classic branch protection for main and required CI checks
- [x] Step 5.6.6 — Independent backend and frontend failure probes block PR merging
- [x] Step 5.6.7 — Quality gates and branch protection squash merge (PR #54, `6a75919`), branch cleanup and synchronized main

- [x] Step 5.7.3 — Frontend final regression (192/192; coverage gates, build and lint passed)
- [x] Step 5.7.4 — Browser E2E final regression (75/75, developer-reported)
- [ ] Step 5.7.5 — Confirm final JMH smoke execution record (earlier compatibility passed)
- [x] Step 5.7.6 — Comprehensive testing documentation ([guide](../docs/TESTING.md))
- [ ] Step 5.7.7 — Final documentation PR CI, squash merge and post-merge verification

### Step 6.3 local completion

- [x] Typed job clients, session isolation and controlled polling
- [x] Protected Matrix Jobs workspace with queued cancellation
- [x] Component and isolated Chromium regression, build, lint and V8 gates

### Step 6.4 local verification

- [x] Verify safe authentication overload feedback and explicit resubmission with MSW
- [x] Run all 325 Vitest cases, the V8 gates, production build, lint and 87 isolated Chromium cases

### Step 6.5 local verification

- [x] Verify 413 feedback, session handling and explicit resubmission for all four forms
- [x] Pass 330 Vitest tests, all four V8 gates, production build, ESLint and 87 isolated Chromium tests

See the [main project documentation](../README.md) for backend architecture, API documentation, and cryptographic benchmark results.
