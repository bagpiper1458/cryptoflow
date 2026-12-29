# CryptoFlow

A Java cryptographic processing and benchmarking project
building toward a cloud-native full-stack platform.

## Overview

CryptoFlow integrates a research-based Dynamic Multiplication
algorithm over GF(2^8) into an experimental AES-128 implementation.
Its primary optimization targets fixed structured matrices whose
precomputed coefficients can be reused across changing input vectors.
The project also provides an independent JCA-based AES-GCM module
and a reproducible performance benchmarking suite.
A Spring Boot backend exposes twelve versioned REST endpoints for status,
registration, login, synchronous JCA-based encryption and decryption,
user profiles, operation history, statistics and asynchronous matrix verification.
Spring Security provides stateless JWT authentication and authorization.
Registration and login share a bounded number of concurrent BCrypt operations.
MariaDB persistence stores user accounts and successful operation metadata
using Spring Data JPA, Hibernate, and versioned Flyway migrations.
A React and TypeScript frontend runs in the same repository, using Vite,
React Router, Tailwind CSS, and Lucide React for a routed application shell.
Axios provides a shared HTTP client for all twelve endpoints, and
the landing page queries the backend status through a Vite development proxy.
The frontend supports registration, login, in-memory JWT sessions, user
profile retrieval, protected routes, and logout. Public pages and the authenticated
workspace use separate responsive layouts, with sidebar navigation and
route-aware breadcrumbs in the workspace. The authenticated dashboard now
presents personal statistics, a Recharts distribution chart, and recent
operation metadata from the backend. Authenticated encryption and decryption
forms now call the existing JCA AES-GCM APIs, with browser key generation,
input validation, and result display. The authenticated history page now
provides server-side pagination, personal statistics, responsive operation
metadata and independent loading and recovery states.
The protected [Matrix Jobs workspace](frontend/README.md#matrix-job-management)
supports submission, owner-scoped browsing and queued cancellation.
The public performance benchmark dashboard visualizes archived JMH
measurements, matrix preparation and evaluation costs, modeled amortization,
experimental AES-128 performance, and allocation traffic without contacting
the backend.
The original route-based lazy-loading change reduced the initial JavaScript
entry chunk by 60.09% relative to the benchmark dashboard baseline.

The project focuses on:

- Software engineering and extensible architecture.
- Cryptographic correctness and automated verification.
- Algorithm optimization and performance benchmarking.
- Backend API development and database integration.
- Scalability, reliability, and cloud-native deployment.

## Project Status

Under active development.

**Step 6.5 implementation and full local verification complete (2026-12-29, UTC+08:00).**
Four authentication and cryptographic POSTs enforce [JSON body limits](#json-request-body-limits)
before MVC binding. The [local regression](docs/TESTING.md#phase-65-local-verification)
passed **1,186 distinct tests** across the backend (769), Vitest (330)
and Playwright (87), up 89 from Step 6.4. All six coverage gates,
production build, ESLint, benchmark reproducibility and JMH compatibility
checks passed. Documentation sign-off, PR review, GitHub Actions, merge,
post-merge verification and issue closure remain pending.

**Step 6.4 implementation and full local verification complete (2026-12-28, UTC+08:00).**
[Password work admission](docs/CONCURRENCY.md#step-64-password-work-admission)
bounds concurrent hashing and verification per application instance.
The [local regression](docs/TESTING.md#phase-64-local-verification) passed
**1,097 distinct tests** across the backend (685), Vitest (325) and
Playwright (87), up 29 from Step 6.3. All six coverage gates, the
production build, lint and JMH compatibility checks passed. This snapshot
records local results before the Step 6.4 squash merge in PR #66.

**Step 6.3 implementation and local verification complete (2026-12-27, UTC+08:00).**
The [local regression](docs/TESTING.md#phase-63-local-verification) passed
**1,068 distinct tests** across the backend (658), Vitest (323) and
Playwright (87), up 237 from Step 6.2. All six coverage gates, production
build, lint and JMH compatibility checks passed. This milestone covers
local work only. PR creation, GitHub Actions, merge, post-merge checks
and issue closure require separate confirmation.

**Step 6.2 implementation and local verification complete (2026-12-25, UTC+08:00).**
Authenticated users can [submit and poll matrix verification jobs](docs/ASYNC_JOBS.md).
The [local regression](docs/TESTING.md#phase-62-local-verification) passed
**831 distinct tests** across the backend (564), Vitest (192) and Playwright (75).
All six coverage gates passed. GitHub Actions checks and PR review are separate
from these local results.

**Phase 6.1 local verification (2026-12-25, UTC+08:00).** The backend
passed **324/324 tests**, including **73 concurrency tests** in eight
classes. The audits and bounded tests found no concurrency defect requiring
a production change. The [concurrency guide](docs/CONCURRENCY.md) explains
the tested interleavings and their limits. These results cover local
implementation and verification only. PR checks and merge are separate
milestones.

The core cryptographic modules and performance benchmarks
have been implemented and evaluated:

- GF(2^8) arithmetic.
- Structured matrix multiplication architecture.
- Recursive Dynamic Multiplication.
- Experimental AES-128 encryption and decryption.
- JCA-based AES-GCM authenticated encryption.
- JMH performance and memory allocation benchmarking.
- Fixed-matrix repeated evaluation and preparation amortization analysis.

Phase 3 (Backend Engineering) is complete for the initial product scope.
The eight REST endpoints, Spring Security, BCrypt password hashing,
JWT authentication, user-owned operation metadata, personal queries,
and interactive OpenAPI 3.1 documentation are implemented.
The Phase 3 backend baseline was **251 passing automated tests** (zero
failures, errors, or skipped tests), including real MariaDB integration tests,
security tests, and OpenAPI contract checks. Swagger UI manual acceptance
and post-security JMH smoke checks have been reported successful.
The 36 previously completed JMH benchmark configurations remain the
reference performance results. The Phase 3 backend was merged into `main`
and post-merge verification was reported successful.

Phase 4 (Frontend Development) is complete for the initial product scope,
including implementation, manual acceptance, and final optimization
post-merge verification. The React and TypeScript
application under `frontend/` now includes client-side routing, separate public
and authenticated workspace layouts, a landing page, a not-found page, and
a functional dashboard, AES-GCM encryption and decryption forms, and
server-side paginated operation history, and a public performance benchmark dashboard.
All nine route scenarios were reported working in local browser checks.
The routing changes have been merged and post-merge build and lint checks
passed. The frontend now includes an Axios API layer, typed request and
response interfaces, normalized errors, and a live backend status component.
Post-merge API integration dependency installation, build, and lint passed.
Frontend authentication is implemented; all 19 manual authentication
checks have now been reported successful, including the previously pending
authenticated login/register redirect in Step 4.10. The authentication changes
were merged in PR #30. The subsequent layout changes passed production build and ESLint
and all 16 reported manual layout checks, including authentication regression
and responsive navigation checks. Layout changes have been squash-merged;
post-merge npm ci, build (381 ms), lint, and branch cleanup were reported successful.
The user dashboard passed all 17 reported manual integration checks and
post-merge verification (PR #34, `f88ee4f`). The encryption and decryption
interfaces passed all 30 reported manual integration checks, production
build and ESLint; PR #36 was squash-merged as `bb0a9ba`, with branch cleanup
confirmed. Operation history and pagination now pass all 20 reported manual
integration checks, production build and ESLint. History PR #38 was
squash-merged as `d9c6835`; branch cleanup and clean `main` synchronized
with `origin/main` were confirmed. The public performance benchmark dashboard
now visualizes 36 configurations and 360 primary measurement observations
from archived JMH results. Data generation, production build, ESLint, and all
24 manual benchmark dashboard integration checks were reported successful.
Benchmark dashboard PR #40 was squash-merged as `36160ff`; post-merge data
generation, build, lint, and clean branch cleanup were confirmed. Step 4.10
adds lazy route imports and route-level Suspense, with a 341.09 kB initial entry
chunk (110.78 kB gzip) versus the 854.67 kB baseline (252.89 kB gzip). All 20
final manual production-preview regression checks, production build and ESLint
were reported successful. Optimization PR #42 was squash-merged as
`a09f1db`; post-merge dependency installation, benchmark data regeneration,
production build, ESLint, and branch cleanup were reported successful.

Phase 5 established the testing infrastructure and CI pipeline. Step 5.1
integrated JaCoCo 0.8.16 into the normal Maven lifecycle. All 251 existing
backend tests passed, HTML and XML coverage reports were generated,
and all five JMH profile compatibility checks were reported passing.
The initial backend coverage baseline is 95.88% instructions,
95.06% lines, 83.50% branches, 93.51% methods, and 100% classes.
Step 5.1 was squash-merged in PR #44 as `0737d2c`; post-merge coverage
matched the baseline and branch cleanup confirmed a clean `main`.

Step 5.2 introduced Vitest 5.1.2 and V8 coverage for the three frontend
utility modules (85 tests, 100% utility statement, branch, function and
line coverage). The changes were squash-merged in PR #46 as `61b5575`;
the utility suite passed again during Step 5.3.

Step 5.3 adds React Testing Library, user-event, jest-dom, jsdom and MSW
component integration testing. The 107 new tests cover backend status,
authentication, cryptographic forms, dashboard and paginated history.
All eight Vitest test files (192 tests) passed, with 75.35% statements,
76.98% branches, 62.84% functions and 75.53% lines across the expanded
frontend coverage scope; the three utilities retain 100% coverage.
PR #48 was squash-merged as `1c79fca`; post-merge regression and branch
cleanup were reported successful.

Step 5.4 adds Playwright 1.66.1 real-browser end-to-end testing against a
dedicated local Spring Boot and MariaDB environment. The suite contains
75 passing Chromium tests across seven spec files, covering public routes,
registration and authentication, AES-128-GCM round trips and failure handling,
dashboard/history and server-side pagination, user isolation, and responsive
layouts. Final regression on `feat/frontend-e2e-testing` was reported
successful: 251 backend JUnit tests, 192 frontend Vitest tests and 75 Playwright
tests, for **518 passing automated tests** across three separate suites.
Clean dependency installation, benchmark data generation (36 configurations,
360 observations), production build, ESLint, Git whitespace and artifact
tracking checks were reported successful. The V8 report matches the Step 5.3
baseline; E2E execution is not included in that coverage report. No new
backend coverage percentages are asserted for this regression.
Step 5.4 was squash-merged in PR #50 as `968993c`; branch cleanup and
a clean, synchronized `main` were confirmed.

Step 5.5 introduces GitHub Actions continuous integration (CI) in
`.github/workflows/ci.yml`. Three independent Ubuntu 24.04 jobs verify
the backend, frontend, and full-stack Chromium E2E suite on pull requests
targeting `main` and pushes to `main`. The PR-triggered workflow passed
all three jobs (251 backend tests, 192 Vitest tests and 75 E2E tests).
The reported successful run showed approximately one minute for Backend
Tests, 30 seconds for Frontend Checks, and three minutes for Playwright
E2E Tests; these are observed workflow durations, not performance benchmarks.
The intentional E2E failure, diagnostic artifacts, cleanup, removal of the
temporary probe and successful recovery were reported verified. PR #52
was squash-merged as `f83740c`; main CI, manual workflow dispatch and
feature-branch cleanup were reported successful.

Step 5.6 enforces backend line (90%) and branch (80%) coverage and
frontend statement (70%), branch (70%), function (60%) and line (70%)
coverage. CI verifies the required coverage files are nonempty.
Backend gate, frontend gate and CI integration each passed six reported
checks. A classic branch protection rule targeting main was created;
separate deliberate backend and frontend threshold failures each
blocked PR merging. Step 5.6 was squash-merged as PR #54 (`6a75919`);
branch cleanup and synchronization with `origin/main` were confirmed.
Step 5.7 consolidated the testing documentation and final regression
baseline. On 2026-12-19, Maven verified all 251 backend tests (zero
failures/errors/skips), JaCoCo gates passed, and 192 Vitest tests passed
in eight files. Production build and ESLint passed; 75 Chromium E2E
tests were also reported passing, for 518 tests across three independent
suites. JaCoCo reported 95.88% instructions, 83.50% branches and 95.06%
lines. V8 reported 75.35% statements, 76.98% branches, 62.84% functions
and 75.53% lines. The Phase 5 record did not include a final JMH smoke
transcript. The [testing guide](docs/TESTING.md) preserves that record
and documents the subsequent Phase 6.1 compatibility checks.

Deployment/CD, broader security reviews, sustained load testing and
cross-browser testing remain planned.

The application is intended for local development and testing only.

## Implemented Features

### GF(2^8) Arithmetic

- Field addition using bitwise XOR.
- Multiplication by x (xtime).
- General field multiplication using shift-and-XOR.
- AES irreducible polynomial (0x11B).
- Input validation and exception handling.
- JUnit parameterized tests.
- Exhaustive verification of all 65,536 multiplication
  input combinations against a reference implementation.

### Structured Matrix-Vector Multiplication

- Common interfaces for interchangeable multiplication strategies.
- Support for Toeplitz and circulant matrices over GF(2^8).
- Separation of matrix preparation and evaluation.
- Naive O(N^2) multiplication with O(N) matrix storage.
- Immutable prepared matrices using defensive copying.
- Reusable contract tests for correctness, input validation,
  immutability, and result independence.

### Dynamic Multiplication

- Java implementation of the recursive Dynamic Multiplication
  research algorithm over GF(2^8).
- Support for Toeplitz and circulant matrices.
- One-time recursive coefficient preparation using immutable trees
  represented by Java records.
- Reuse of prepared matrices across changing input vectors without
  recomputing matrix-dependent coefficients.
- O(N^log2(3)) evaluation complexity.
- Offset-based recursive evaluation.
- O(N) auxiliary workspace using reusable scratch regions
  within each evaluation.
- No recursive array allocations during vector evaluation.
- Independent evaluation buffers for concurrent invocations.
- Shared input validation across multiplication strategies.
- 960 reproducible randomized comparisons against the
  naive baseline across matrix sizes from 1 to 128.

### Algorithm Comparison

| Metric | Naive | Dynamic |
|---|---|---|
| Preparation time | O(N) | O(N^log2(3)) |
| Evaluation time | O(N^2) | O(N^log2(3)) |
| Prepared matrix storage | O(N) | O(N^log2(3)) |
| Auxiliary evaluation space | O(1) | O(N) |
| GF multiplications per evaluation | N^2 | N^log2(3) |

Both implementations support square matrices with positive
power-of-two dimensions.

Auxiliary evaluation space excludes the returned output array
and prepared matrix storage.

The Dynamic Multiplication exponent is log2(3),
approximately 1.585.

Dynamic Multiplication trades additional preparation time,
coefficient storage, and auxiliary workspace for a reduction
in finite-field multiplication counts.

The primary use case is repeated multiplication with a fixed
matrix: prepare the matrix once, then evaluate it against
multiple input vectors. For K evaluations, the modeled average
cost is `P / K + E`, where P is preparation time and E is
per-vector evaluation time.

Theoretical reductions in finite-field multiplication counts
do not necessarily translate into equivalent runtime speedups.
See [Performance Benchmarking](#performance-benchmarking) for
measured results and limitations.

### Experimental AES-128

- Complete AES-128 single-block encryption and decryption.
- Column-major AES state representation.
- SubBytes and InvSubBytes transformations.
- ShiftRows and InvShiftRows transformations.
- MixColumns and InvMixColumns transformations.
- AES-128 key expansion with 11 round keys.
- Interchangeable Naive and Dynamic MixColumns strategies.
- Constructor-based dependency injection.
- Reusable key schedules and prepared matrices.
- Independent mutable state for each block operation.
- NIST known-answer and intermediate-state verification.
- 512 reproducible encryption and decryption comparisons
  against Java JCA.
- Input validation and defensive copying.

This implementation is intended for research, education,
and performance benchmarking only.

### JCA AES-GCM Authenticated Encryption

- AES-128-GCM authenticated encryption and decryption.
- Java Cryptography Architecture (JCA) integration.
- SecureRandom-based 96-bit nonce generation.
- 128-bit authentication tags.
- Variable-length plaintext support.
- Additional Authenticated Data (AAD) support.
- Binary encrypted payload format.
- Authentication failure detection.
- Input validation and immutability.
- Independent Cipher instances for each operation.
- No persistent request-specific key or plaintext state.

Encrypted payload format:

`[12-byte nonce][ciphertext][16-byte authentication tag]`

The implementation is independent of the experimental
AES-128 block cipher and its matrix multiplication strategies.

Secure key management, key rotation, and per-key encryption
limits remain the responsibility of the calling application.

### Spring Boot Backend

- Spring Boot 4.2.0 with Spring MVC and embedded Tomcat.
- Spring-managed cryptographic configuration and constructor injection.
- Framework-independent JCA AES-GCM core behind a service layer.
- Executable application JAR with the `app` classifier.
- Twelve versioned REST endpoints, three public and nine protected by bearer JWTs.
- [Bounded JSON reads](docs/CONCURRENCY.md#bounded-json-request-processing) for registration, login, encryption and decryption, including chunked requests.
- Shared password-work capacity with immediate [HTTP 503 feedback](#authentication-api-contract) on saturation.
- Owner-scoped matrix jobs with a dedicated worker pool, bounded queue,
  per-user quotas, rolling rate limits and five-minute terminal retention.
- Filtered job pages, same-owner detail lookup and cancellation while still queued.
- Java record request/response DTOs and Jackson JSON conversion.
- Base64 transport of binary inputs and outputs.
- Jakarta Bean Validation and decoded binary length validation.
- Centralized API size constants and custom input exceptions.
- Controller advice with stable error codes for handled crypto errors.
- Redacted DTO string representations and `Cache-Control: no-store`
  on successful cryptographic responses and handled crypto errors.
- Full-context MockMvc integration tests and Mockito MVC slice tests.
- OpenAPI 3.1 specification and interactive Swagger UI via Springdoc.
- API metadata, operation descriptions, response schemas, and examples.
- Automated verification of the generated specification and executable examples.
- Separate JMH benchmark packaging preserved by design.

The status endpoint is a basic liveness response, not a dependency
health check. The encryption APIs accept caller-supplied test keys;
key management, TLS, and additional deployment safeguards remain
future work.

### MariaDB Persistence and Database Migration

- MariaDB 11.4 LTS local development service managed by Docker Compose.
- Loopback-only published database port and named persistent volume.
- Dedicated non-root development database account and ignored `.env` file.
- Spring Data JPA repository, Hibernate ORM, MariaDB Connector/J, and HikariCP.
- Versioned Flyway SQL migration and Hibernate schema validation.
- Successful encryption/decryption operation metadata stored with UTC timestamps.
- Failed validation and authentication failures do not create operation records.
- Handled persistence failures return the existing generic HTTP 500 error contract.
- Isolated MariaDB integration tests using Testcontainers and Spring Boot service connections.

User accounts store a username, BCrypt password hash, ID, and UTC
creation timestamp. Successful operation records store an ID, user ID,
operation type, and UTC timestamp. No cryptographic keys, plaintext,
ciphertext, nonce, authentication tag, or AAD are persisted by this path.
Legacy anonymous records are retained with NULL user IDs and excluded
from all personal history and statistics queries.

### Authentication, Authorization and User Dashboard

- Registration with lowercase-normalized usernames and a database uniqueness constraint.
- BCrypt password hashing (cost factor 12); minimum 15 Unicode code points,
  maximum 72 UTF-8 bytes, with validation before hashing.
- Both authentication POSTs check the 4,096-byte body limit before MVC binding, username lookup and password work. Bearer authentication can perform a separate user lookup earlier.
- Registration and login share four concurrent BCrypt slots by default.
  The [instance setting](docs/CONCURRENCY.md#configuration-and-scope)
  accepts 1–32. This controls concurrency without a time-based request limit.
- Generic login errors for unknown usernames and incorrect passwords.
- Signed HS256 JWT access tokens with a 900-second lifetime, issuer
  `cryptoflow`, audience `cryptoflow-api`, and positive user ID subject.
- Signature, issuer, audience, expiration and subject validation, plus
  a database existence check on bearer authentication.
- Stateless Spring Security resource server; explicit public endpoints
  and default-deny authorization for unlisted routes.
- User identity obtained from the validated principal, not client-supplied IDs.
- Profile DTOs omit passwords and password hashes.
- Personal operation history sorted by creation time and ID descending,
  with zero-based offset pagination (default size 20, maximum 100).
- Per-user encryption/decryption statistics and real-database isolation tests.
- Consistent handled security errors, including JSON HTTP 401 and 403,
  sanitized bearer challenges, and no-store responses.
- Swagger HTTP Bearer authentication and automated security contract checks.

Tokens are signed, not encrypted. Authentication is distinct from AES-GCM
message authentication. No refresh tokens, server-side token revocation,
role administration, or production login rate limiting are implemented.

### React Frontend Architecture and Routing

- React 19 and TypeScript 6 application scaffolded with Vite 8.
- Independent npm build environment under `frontend/` in the same repository as the Java backend.
- ESLint configuration and committed dependency lockfile for reproducible installs.
- Responsive CryptoFlow landing page and shared header, navigation, and footer.
- Tailwind CSS 4 via its Vite plugin and CSS-first design tokens.
- Lucide React icons and a reusable page placeholder component.
- React Router declarative routing with nested layout and a catch-all not-found page.
- Nine manually verified route scenarios, including the not-found page.
- TypeScript compilation, production build, and lint verified for the initialization baseline.
- Generated dependencies and build output excluded from version control.

The landing page calls the public status API. After registration and login,
users can view live dashboard data, encrypt and decrypt messages, page
through operation history and manage matrix jobs. The public benchmark
page displays archived JMH results independently of backend availability.
Frontend route guards control navigation. Backend
authorization remains enforced independently.

### Frontend API Integration

- Shared Axios instance with a relative `/api/v1` base URL, JSON Accept header, and 10-second timeout.
- Vite proxy forwards `/api` to `http://127.0.0.1:8080` without rewriting paths.
- Twelve typed endpoint wrappers, including four for matrix jobs.
- Explicit bearer-token arguments for the nine protected wrappers. The response interceptor handles rejection of the current session token.
- Normalized backend JSON errors, HTTP failures, network failures, and timeouts.
- [Request-size recovery](frontend/README.md#request-body-limits-and-recovery) with safe 413 feedback and explicit resubmission.
- Landing-page status component with loading, connected, error, and manual retry states, plus cancellation on unmount.

The status endpoint checks application liveness only. The UI uses all
twelve wrappers. TypeScript interfaces do not validate JSON at runtime.
Do not log or persist access tokens, passwords, cryptographic keys or
request and response bodies.

### Frontend Authentication

- Registration and login forms with client-side validation and backend error feedback.
- [Size rejection](frontend/README.md#authentication-request-size-recovery) keeps the user anonymous on the same form without requesting a profile.
- [Authentication capacity recovery](frontend/README.md#authentication-capacity-recovery) with safe feedback and explicit resubmission.
- React authentication context, provider, and `useAuth` hook.
- In-memory JWT session and user profile loaded through `GET /api/v1/users/me` after login.
- Protected routes for dashboard, encryption, decryption, history and matrix jobs. Home and Benchmarks remain public.
- Authentication-aware navigation, logout, and landing-page action.
- Session expiry timer with focus and visibility checks; Axios response interceptor clears a session only when HTTP 401 rejects its current bearer token.
- No access token or password persistence in local or session storage by the application.

Reloading the SPA requires signing in again. Logout clears only the frontend session; it does not revoke server-issued tokens. There is no refresh token flow. In-memory storage limits persistence but does not prevent XSS. Frontend route guards are a user-interface control; Spring Security independently enforces API authorization.

### Application Layout and Navigation

- `PublicLayout` provides the public header, authentication-aware actions, and footer for home, login, registration, benchmarks, and not-found pages.
- `WorkspaceLayout` provides the authenticated page shell with `WorkspaceSidebar`, `WorkspaceHeader`, breadcrumbs, and shared footer.
- Sidebar `NavLink` components highlight the active route; breadcrumbs reflect the current workspace page.
- **RESEARCH** places Jobs before Benchmarks. The Jobs breadcrumb reads **Dashboard / Matrix Jobs**.
- At the Tailwind `lg` breakpoint (1024 CSS pixels with default settings), the workspace switches from top navigation to a left sidebar. Smaller screens use visible navigation rather than a collapsed hamburger menu.
- In-app links preserve the in-memory authentication session when switching between public and workspace layouts. Benchmarks remain public, and authenticated users can return to the dashboard from the public header.
- All 16 manual layout integration checks were reported passing, including desktop/mobile emulation and authentication regression.

History and benchmarks are functional. No backend API or authentication provider changes are required for the layout split.

### Frontend User Dashboard

- The authenticated dashboard displays the current user's total successful operations, encryption and decryption counts, and the five latest operations.
- Recharts renders a responsive operation distribution donut chart with counts, percentages, tooltips, and a dedicated zero-operation state.
- `useDashboard` fetches statistics and the first five history records in parallel, using explicit bearer authentication and `AbortController` cleanup. Refresh and retry reissue both requests.
- Reusable `StatCard`, `OperationDistribution`, and `RecentActivity` components separate presentation from data fetching; shared formatters display numbers, percentages, and timestamps in the browser's local timezone.
- User information is reused from the authenticated context; dashboard content is remounted when the session token changes.
- Loading, error, and empty states are implemented. The existing `BackendStatus` component is reused after dashboard data loads, with independent status retry.
- Dashboard actions navigate to functional encryption and decryption pages and the functional operation history page.

The dashboard uses existing APIs; no backend API or database schema changes are needed. Statistics and history are separate requests, not a single database snapshot. A failure of either request shows the dashboard error state. The public status endpoint checks application liveness, not database readiness.

### Frontend Encryption and Decryption

- Authenticated `/encrypt` and `/decrypt` pages share `CryptoForm`, with mode-specific input, actions, and result display.
- `encoding.ts` provides strict standard Base64 decoding (canonical padded or unpadded), byte encoding, and UTF-8 conversion. Invalid Unicode input is rejected; decrypted non-UTF-8 data is displayed as Base64.
- `cryptoValidation.ts` validates decoded 16-byte keys, nonempty UTF-8 plaintext up to 65,536 bytes, optional UTF-8 AAD up to 4,096 bytes, and decoded payloads of 28–65,564 bytes (up to 87,420 Base64 characters). The server remains authoritative for validation.
- Encryption keys can be generated with browser `crypto.getRandomValues()` in a secure context, shown or hidden, and explicitly copied. Nonces are generated by the backend.
- Existing authenticated AES-GCM endpoints perform encryption and decryption. Results can be copied, and users can navigate to the opposite operation or dashboard. Keys and AAD must be retained by the caller; sensitive values are not transferred automatically between pages.
- A request guard and disabled fieldset prevent concurrent submissions from the same form. Optional `AbortSignal` support cancels the client request on unmount. Input edits and Clear remove stale results and errors; navigation and logout discard form state.
- Successful operations update dashboard statistics, recent activity and history when the corresponding page is revisited.
- A 413 restores controls, preserves the session and shows no new result. The user can correct the input and resubmit. On the frontend, Step 6.5 changed only tests.

This is a server-side text encryption demonstration, not a zero-knowledge or client-side encryption service. Base64 is an encoding, not encryption. Keys, plaintext and AAD are sent to the backend as applicable; the local HTTP environment must use test data only. Clipboard access can fail and copied values may remain in the system clipboard. Form cleanup is not secure memory erasure, and aborting a client request does not guarantee cancellation or rollback on the server. Duplicate-submission protection is not server-side idempotency. Files, binary input forms, and persistent key management are outside the current scope.

### Frontend Operation History and Pagination

- Authenticated `/history` displays the current user's successful-operation statistics and paginated metadata, using existing statistics and history APIs.
- `useOperationHistory` manages independent history and statistics effects, with request keys and `AbortController` cleanup. Page and size changes fetch history only; refresh and retry fetch both endpoints.
- `OperationTable` renders a semantic table at 640 CSS pixels and above, and compact mobile records below that breakpoint. It displays operation ID, type and local-time timestamp using existing formatters and backend ordering.
- `Pagination` supports first, previous, numbered, next and last accessible page navigation, with up to five visible numbered buttons. The UI uses one-based page numbers; API page indexes start at zero.
- Page size defaults to 5, with options 5, 10, 20, 50 and 100. Changing size returns to the first page; refresh preserves page and size. Navigation respects the backend maximum page index of 10,000.
- Independent loading and error states, empty-account and out-of-range-page states, retry, refresh, and a link to encryption for empty accounts are implemented.
- History content is keyed by the session token. Leaving the page or switching sessions resets local pagination state; no history state is persisted to browser storage.
- No new dependencies, backend API changes or database migrations are required.

The backend enforces user ownership and provides newest-first ordering by timestamp and ID. Only successful operation metadata is returned; keys, plaintext, ciphertext and AAD are not stored in operation records. Offset-based pagination can shift when records are added concurrently. Statistics and history are independent requests, not an atomic database snapshot. Page and size are not stored in the URL. Filtering, deletion and export are outside this milestone. Client request cancellation does not guarantee server-side cancellation. Step 5.3 tests dashboard/history abort signals on unmount; additional cancellation race-condition tests remain planned.

### Frontend Matrix Job Management

Authenticated users can submit a bounded Toeplitz or circulant comparison,
filter and page through their own jobs, inspect outcomes on the same
page and request cancellation while queued. The [workspace](frontend/README.md#matrix-job-management)
uses one completion-driven polling stream. A comparison mismatch is a
completed result. The public benchmark dashboard remains independent.

### Frontend Performance Benchmark Dashboard

- Public `/benchmarks` route displays archived JMH results without login, Spring Boot, MariaDB, or a benchmark-specific API.
- `frontend/scripts/generate-benchmark-data.mjs` reads the archived matrix and AES JMH JSON files and generates `frontend/src/data/benchmarkResults.ts`. The reported dataset contains 30 matrix and six AES configurations, with 360 primary measurement observations (two forks of five measurement iterations per configuration).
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

See [Benchmark Report](benchmarks/BENCHMARKS.md) for methodology, results, limitations,
and reproduction commands.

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

### Frontend Optimization and Lazy Loading

- Home and Not Found remain eagerly imported; Login, Register, Dashboard,
  Encryption, Decryption, History, Jobs and Benchmarks use React `lazy(() => import(...))`.
- Each lazy route is wrapped in a route-level `Suspense` boundary in
  `AppRoutes.tsx`. The shared `PageLoading.tsx` component uses an accessible
  status message and a reduced-motion-aware loading indicator.
- Public and workspace layouts, `ProtectedRoute`, and the in-memory
  authentication provider remain outside the lazy page boundary, so navigation
  and session ownership are preserved across route transitions.
- Vite automatically extracts route-specific and shared dependencies, including
  the shared Recharts chart chunk and common authentication and crypto forms.
  No new dependency, manual chunk configuration, warning-limit change,
  backend endpoint, or database migration was needed.

A loading fallback does not itself handle a failed dynamic import; a dedicated
chunk-load error recovery policy and automated tests remain future work.
Production deployment must preserve SPA routing and provide appropriate asset
and API hosting; Vite preview is a local verification tool, not production hosting.

## Software Architecture

The matrix multiplication module separates algorithm selection,
matrix preparation, and vector evaluation through common interfaces.

```text
MatrixMultiplier (interface)
    |
    +-- NaiveMatrixMultiplier
    |
    +-- DynamicMatrixMultiplier

PreparedMatrix (interface)
    |
    +-- size()
    |
    +-- multiply(vector)

Shared Components
    |
    +-- GaloisField
    |
    +-- MatrixValidation
```

This architecture enables different multiplication strategies
to be substituted without changing client-side computation logic.
It also makes one-time matrix preparation explicit:

```java
MatrixMultiplier multiplier = new DynamicMatrixMultiplier();
PreparedMatrix prepared = multiplier.prepareCirculant(firstColumn);

// Reuse the same prepared matrix for different input vectors.
int[] y1 = prepared.multiply(x1);
int[] y2 = prepared.multiply(x2);
```

Here `firstColumn`, `x1`, and `x2` are compatible field-element
arrays supplied by the caller. Each evaluation uses independent
working buffers.

### Backend Request Flow

```text
HTTP Client (React, Swagger UI or other API client)
    |
    v
Embedded Tomcat / Spring Security Filter Chain
    |  Job routes only: global rate limit before bearer authentication
    |  JWT signature and claims validation
    |  UserJwtAuthenticationConverter --> UserRepository (existence check)
    |  Public routes / authenticated routes / default deny
    |  Job routes only: per-user limit and input checks after authorization
    |  JsonRequestSizeFilter: media and bounded body checks on four POSTs only
    v
Spring MVC DispatcherServlet
    +-- StatusController --> StatusResponse
    |   Auth and Crypto: Jackson binding and DTO Bean Validation before controller entry
    +-- AuthController --> AuthService / LoginService
    |       +-- Validate and look up the normalized username via UserRepository
    |       +-- PasswordWorkLimiter --> BCrypt PasswordEncoder on the request thread
    |       +-- After release: save registration or check credentials before issuing a JWT
    +-- CryptoController
    |       +-- CryptoInputDecoder (Base64 and decoded byte limits)
    |       +-- CryptoService (validated user ID and decoded inputs)
    |       +-- AesGcmCipher --> JCA AES/GCM/NoPadding
    |       +-- On success: CryptoOperationRepository (validated user ID)
    +-- JobController --> JobService
    |       +-- JobRegistry (in-memory reservations, owner snapshots and reconciliation)
    |       +-- BoundedJobExecutor --> MatrixJobProcessor (Naive and Dynamic)
    +-- UserQueryController --> UserQueryService (read-only queries)
            +-- UserRepository / CryptoOperationRepository
                    |
                    v
            Hibernate / HikariCP / MariaDB Connector/J --> MariaDB

SecurityErrorHandler / scoped controller error handlers --> ApiErrorResponse
Responses --> Jackson JSON serialization / HTTP response
```

The [request processing diagram](docs/CONCURRENCY.md#bounded-json-request-processing)
shows where security, media and size checks can stop a request. The
[workload diagram](docs/CONCURRENCY.md#layered-request-and-workload-protection)
shows which operations reach BCrypt, AES-GCM or the Job executor.

The cryptographic service delegates to the framework-independent JCA core.
Each operation creates its own `Cipher`. The service does not retain
request-specific keys or data. [Concurrent API tests](docs/CONCURRENCY.md#7-concurrent-api-persistence)
exercise the shared service with independent authenticated requests.
The experimental AES-128 implementation is not used by the REST APIs.

[Matrix submission](docs/ASYNC_JOBS.md#3-architecture) returns HTTP 202
with a job URI. Workers compare server-generated fixtures. Listing copies
an owner snapshot under lock and pages it after unlock. Cancellation must
remove the exact queued submission before dispatch. Job state lives in one
JVM and disappears on restart. Only authentication needs a user
lookup for these requests. Matrix work creates no crypto operation history.

Protected requests are authenticated before reaching the controller. JWTs
carry the user's ID as their subject. A signed token for a nonexistent user is
rejected. Controllers use the authenticated principal to assign operation
ownership and scope personal queries. The database foreign key enforces
referential integrity; it does not itself enforce per-user authorization.
The JWT existence check requires a database lookup on each bearer-authenticated
request. CSRF protection is disabled for this stateless bearer-header API;
reassess this design if cookie-based authentication is introduced.

### Frontend Routing Architecture

```text
Browser --> App (BrowserRouter / AuthProvider) --> AppRoutes
    |
    +-- PublicLayout (public header / footer)
    |   +-- Outlet: Home, Login, Register, Benchmarks, Not Found
    |
    +-- ProtectedRoute (redirect unauthenticated users to Login)
        +-- WorkspaceLayout (sidebar / header / breadcrumbs / footer)
            +-- Outlet: Dashboard, Encryption, Decryption, History, Jobs
```

Shared design tokens are defined in `frontend/src/index.css` using Tailwind
CSS `@theme`. Lucide React supplies icons. Home and Not Found are eager
imports; the remaining eight routes use dynamic page imports with route-level
Suspense fallbacks. Layouts and AuthProvider are not lazy page children.

| Route | Page | Current implementation | Access |
|---|---|---|---|
| `/` | Home | Landing page with backend status | Public |
| `/login` | Login | Functional form | Public; authenticated users redirect to dashboard (manual redirect check passed) |
| `/register` | Register | Functional form | Public; authenticated users redirect to dashboard (manual redirect check passed) |
| `/dashboard` | Dashboard | Live statistics, distribution chart, recent activity | Authenticated |
| `/encrypt` | Encryption | AES-128-GCM text encryption form | Authenticated |
| `/decrypt` | Decryption | AES-128-GCM payload decryption form | Authenticated |
| `/history` | Operation History | Personal statistics and server-side paginated operation metadata | Authenticated |
| `/jobs` | Matrix Jobs | Verification form, owner list, detail panel and queued cancellation | Authenticated |
| `/benchmarks` | Performance Benchmarks | Archived JMH charts, amortization and allocation analysis | Public |
| `*` | Not Found | 404 page | Public |

Public pages use `PublicLayout`. The five authenticated feature pages use
`WorkspaceLayout` nested inside `ProtectedRoute`. The workspace sidebar links
to the public benchmarks page and home without a full reload.

Protected routes redirect unauthenticated visitors to `/login`. Authenticated
users can navigate to protected pages within the SPA. The login and registration
forms redirect authenticated users to the dashboard; the manual check was
reported passing during Step 4.10.
The client-side not-found page does not imply an HTTP 404 response from the
SPA host. Production hosting will require a history fallback for frontend
routes, without rewriting backend API requests to the frontend entry point.

### Frontend Authentication Flow

```text
AuthForm -> AuthProvider.signIn -> POST /api/v1/auth/login
         -> GET /api/v1/users/me (Bearer JWT)
         -> in-memory session -> authenticated navigation / ProtectedRoute
```

This flow shows a successful login. A login 413 stops before the profile
request. Registration and login both allow [explicit resubmission](frontend/README.md#authentication-request-size-recovery).

The session deadline is derived from the login response `expiresIn` and the
request start time. The provider checks expiry on a timer, focus and visibility
changes, and cleans up listeners and the response interceptor. A 401 response
clears only the session whose bearer token matches the rejected request.
Registration redirects to login; login redirects to the dashboard. Logout
and reload clear local session state without revoking the backend JWT.

### Frontend API Request Flow

```text
React page/component
    -> typed API wrapper (src/api/)
    -> shared Axios client (/api/v1)
    -> Vite development proxy (127.0.0.1:5173/api/...)
    -> Spring Boot (127.0.0.1:8080/api/...)
```

`src/types/` defines the API contracts. `normalizeApiError` converts errors into a consistent status, code, and message structure. The status component calls `GET /api/v1/status` on mount and manual refresh. The Vite proxy is development-only; production hosting must provide equivalent API routing and an SPA history fallback. The backend independently validates bearer tokens and authorization.

For an application 413, the form displays the public backend message.
A non-JSON proxy response uses the [HTTP status fallback](frontend/README.md#request-body-limits-and-recovery).

For matrix jobs, `useJobs` coordinates selected snapshots, `useJobPolling`
and `useJobActions` through the shared client. See the [read and mutation policies](frontend/README.md#controlled-polling-and-expiration).

### Frontend Cryptographic Operation Flow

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

### Frontend Operation History Flow

```text
AuthContext -> HistoryPage / HistoryContent (session-keyed)
    -> useOperationHistory(accessToken, page, size)
        -> GET /api/v1/crypto/operations?page=0&size=5
        -> GET /api/v1/crypto/statistics (initial load / refresh / retry)
    -> StatCard / OperationTable / Pagination
    -> page or size change: fetch only requested history page
    -> refresh or retry: fetch history and statistics
```

### Frontend Benchmark Data Flow

```text
Archived JMH JSON (benchmarks/results/)
    -> scripts/generate-benchmark-data.mjs
    -> src/data/benchmarkResults.ts
    -> BenchmarksPage / ComparisonChart (Recharts)
    -> summary cards, matrix and AES charts, amortization and allocation analysis
```

This static dataset is bundled with the frontend. No REST request or
database connection is required to render the benchmark page.

### API Documentation Architecture

```text
OpenApiConfiguration + OpenApiSecurityConfiguration + Controller / DTO annotations
    |
    v
Springdoc --> /v3/api-docs (OpenAPI JSON) --> Swagger UI
    |
    v
OpenApiDocumentationTest (MockMvc + JsonPath)
```

Springdoc derives API paths, schemas, and Bean Validation constraints
from the application. Explicit Swagger annotations describe operation
semantics, decoded binary size limits, error responses, and examples.
The four Auth and Crypto POSTs document application 413 and 415 responses
with the shared error schema and cache policy. Job errors remain separate.
The OpenApiCustomizer declares bearerAuth only on the nine protected
operations and documents shared security errors. Documentation does not
replace runtime validation or authorization.

### Persistence Architecture

```text
Spring Boot startup --> Flyway versioned migrations --> MariaDB
                    --> Hibernate schema validation --> JPA repositories

users (1) <--- nullable user_id foreign key --- (N) crypto_operations
```

| Table | Column | Type / Constraint |
|---|---|---|
| `users` | `id` | BIGINT, primary key, auto-increment |
| `users` | `username` | VARCHAR(64), NOT NULL, UNIQUE, ASCII binary collation |
| `users` | `password_hash` | VARCHAR(255), NOT NULL |
| `users` | `created_at` | DATETIME(6), NOT NULL, UTC by convention |
| `crypto_operations` | `id` | BIGINT, primary key, auto-increment |
| `crypto_operations` | `user_id` | BIGINT, nullable foreign key to `users.id` |
| `crypto_operations` | `operation_type` | VARCHAR(16), NOT NULL, CHECK (ENCRYPT / DECRYPT) |
| `crypto_operations` | `created_at` | DATETIME(6), NOT NULL, UTC by convention |
| `flyway_schema_history` | — | Flyway-managed migration history |

| Migration | Purpose |
|---|---|
| `V1__create_crypto_operations.sql` | Initial operation metadata schema |
| `V2__create_users.sql` | User accounts and unique usernames |
| `V3__add_user_id_to_crypto_operations.sql` | User ownership, foreign key, and composite indexes |

Indexes `(user_id, created_at, id)` and `(user_id, operation_type)` support
personal history and statistics. The foreign key uses RESTRICT for parent
updates/deletes. Legacy rows retain NULL ownership; the API assigns a positive
user ID to new successful operations. Flyway owns schema changes; Hibernate
uses `ddl-auto=validate`. DATETIME itself has no timezone; application timestamps
are UTC by convention, and dashboard DTOs convert them to UTC instants.

The service writes a record after a successful AES-GCM operation using the
repository transaction. A handled persistence failure produces a generic HTTP
500 rather than returning the crypto result. Metadata is not an exactly-once
request ledger or a complete audit log: database commit and HTTP delivery are
not atomic. Offset pagination can shift when new operations arrive between
page requests. No account deletion or retention API is implemented.

### Engineering Principles

- Separation of concerns.
- Abstraction and encapsulation.
- SOLID principles.
- Strategy Pattern.
- Constructor-based dependency injection.
- Immutability and defensive copying.
- Reusable API contracts.
- Test-driven development.
- Reproducible automated testing.

## Testing and Verification

The project emphasizes correctness, reproducibility,
and regression testing through automated verification.

See the [Step 6.5 local results](docs/TESTING.md#phase-65-local-verification)
for counts and [coverage](docs/TESTING.md#phase-65-jacoco-results), the [concurrency guide](docs/CONCURRENCY.md)
for password admission, transaction isolation and cancellation races,
and the [Job guide](docs/ASYNC_JOBS.md) for contracts and deadlines.
The testing guide retains Phase 5, [Step 6.1](docs/TESTING.md#phase-61-local-verification),
[Step 6.2](docs/TESTING.md#phase-62-local-verification),
[Step 6.3](docs/TESTING.md#phase-63-local-verification) and
[Step 6.4](docs/TESTING.md#phase-64-local-verification) results.

### Testing Strategies

- Unit testing.
- Parameterized testing.
- Exhaustive testing.
- Known-answer testing.
- Boundary and invalid input testing.
- Shared contract testing.
- Randomized differential testing.
- Immutability and defensive copying verification.
- Reusability and result independence verification.
- Regression testing.
- Bounded concurrent calls and controlled transaction interleavings.
- Spring Boot application-context and MockMvc integration testing.
- Instrumented servlet streams and real HTTP/1.1 fixed-length, chunked and interrupted uploads against embedded Tomcat.
- Web MVC slice testing with Mockito and interaction verification.
- API error mapping, binary round trips, and boundary validation.
- Generated OpenAPI contract checks and executable documentation examples.
- Real MariaDB integration testing with Testcontainers and Flyway.
- Repository CRUD, derived query, rollback, and constraint verification.
- API-to-database integration testing and simulated persistence failure mapping.
- Registration, BCrypt, login and JWT claims/signature validation.
- Password capacity rejection and recovery, connection lifecycles and mixed workloads.
- Default-deny authorization, nonexistent-user rejection and security error contracts.
- Cross-user isolation, spoofed query ID rejection, pagination and per-user statistics.
- OpenAPI bearer security scheme and public/protected operation contract testing.
- Frontend utility unit and parameterized testing with Vitest.
- Browser API mocking for secure-context key generation and V8 coverage reporting.
- React Testing Library, user-event and jsdom component integration tests.
- MSW HTTP response mocking, request assertions, independent loading/error
  states, pagination efficiency, cancellation signals and session lifecycle verification.
- Playwright Chromium browser E2E tests with real HTTP requests, a dedicated
  MariaDB database, Spring Boot, JWT authentication and viewport checks.

### Verification Results

| Verification | Coverage |
|---|---|
| GF(2^8) multiplication | 65,536 input combinations |
| Randomized matrix comparisons | 960 comparisons |
| Matrix types | Toeplitz and circulant |
| Matrix dimensions in the original differential tests | 1, 2, 4, 8, 16, 32, 64, 128 |
| Matrix job dimensions | 64, 128, 256, 512 |
| AES MixColumns | Known-answer test vector |
| Randomized testing | Fixed random seeds |

### Current Backend Test Results

| Test Suite | Tests |
|---|---:|
| Galois Field Tests | 32 |
| Naive Matrix Multiplier Tests | 12 |
| Dynamic Matrix Multiplier Tests | 12 |
| Matrix Multiplier Differential Tests | 16 |
| MixColumns Tests | 9 |
| AES State Tests | 13 |
| AES Key Schedule Tests | 14 |
| Experimental AES-128 Tests | 13 |
| AES-GCM Tests | 12 |
| Application Smoke Test | 1 |
| Status Controller Integration Tests | 3 |
| Crypto Service Tests | 5 |
| Crypto Configuration Integration Tests | 2 |
| Crypto Input Decoder Tests | 16 |
| JSON Request Size Filter Tests | 58 |
| JSON Request Boundary Integration Tests | 9 |
| JSON Request HTTP Integration Tests | 8 |
| Crypto Error Handling Integration Tests | 4 |
| Crypto Controller Integration Tests | 13 |
| Crypto Controller Mockito Tests | 4 |
| OpenAPI Documentation Tests | 22 |
| Crypto Operation Repository Tests | 6 |
| Crypto Persistence Integration Tests | 5 |
| User Repository Tests | 4 |
| User Registration Integration Tests | 8 |
| User Login Integration Tests | 6 |
| Security Integration Tests | 16 |
| Crypto Operation Ownership Tests | 6 |
| User Query Integration Tests | 11 |
| User Registration Concurrency Integration Tests | 5 |
| AES-GCM Concurrency Tests | 6 |
| Experimental AES-128 Concurrency Tests | 10 |
| Matrix Multiplier Concurrency Tests | 32 |
| Crypto API Concurrency Integration Tests | 6 |
| Authentication Concurrency Integration Tests | 5 |
| User Query Concurrency Integration Tests | 5 |
| Transaction Rollback Concurrency Integration Tests | 4 |
| Job execution configuration and bounded executor (2 suites) | 41 |
| Job registry, processor and service (4 suites) | 58 |
| Job request parser, rate limiter and request filter (3 suites) | 112 |
| Job controller, API, concurrent API and HTTP transport (4 suites) | 27 |
| Job lifecycle, quotas, shutdown, route protection and HTTP capacity (5 suites) | 18 |
| Job listing, query parsing, concurrency and integration (4 suites) | 56 |
| Queued cancellation, concurrency, shutdown and integration (4 suites) | 18 |
| Authentication Resource Configuration Tests | 11 |
| Password Work Limiter Tests | 7 |
| Authentication Resource Integration Tests | 2 |
| Database Resource Lifecycle Integration Tests | 4 |
| Resource Isolation Concurrency Tests | 2 |
| **Total** | **769** |

Step 6.5.6 passed **769 tests in 68 executable classes** with zero
failures, errors, skips or Surefire retries. The [request-size selector](docs/TESTING.md#request-size-and-workload-suites)
covered 113 cases, the resource selector 26 and the asynchronous selector
352. All 22 OpenAPI cases overlap between the first and third selectors.
The 469 distinct focused cases are part of the full backend inventory.

Step 6.4.6 passed **685 tests in 65 executable classes** locally with zero
failures, errors, skips or Surefire retries. The [resource selector](docs/TESTING.md#resource-management-suites)
covered 26 cases. The [27-class asynchronous selector](docs/TESTING.md#asynchronous-job-suites)
covered 347, including all 17 OpenAPI cases. The additional OpenAPI case
checks authentication capacity. Both selectors are subsets of the full run.

Step 6.3.7 passed **658 tests in 60 classes** locally on 2026-12-27 with
zero failures, errors or skips. The [27-class job regression](docs/TESTING.md#asynchronous-job-suites)
covered 346 of these tests, including the 16 OpenAPI cases at that milestone.
Three 18/18 cancellation runs repeated a subset. The original 73
concurrency cases remained in the full run.

Step 6.2.7 passed **564 tests in 52 suites** locally on 2026-12-25 with
zero failures, errors, skips or Surefire retries. All 73 Step 6.1 concurrency
tests ran. The 252 job-related cases include 12 existing OpenAPI tests,
so Step 6.2 added **240** backend cases. Embedded Tomcat tests checked the
4,096-byte submission limit with real chunked requests.

**Phase 6.1 historical test inventory.** On 2026-12-25, the standard
Maven build ran 324 tests in 34 suites with
zero failures, errors or skips. This includes all 73 concurrency cases.
The **591-test project inventory** combines those 324 backend tests with
192 Vitest and 75 Playwright tests verified in Phase 5. Step 6.1.7 did
not rerun either frontend suite.

Additional verification includes:

- 65,536 exhaustive GF(2^8) multiplication comparisons.
- 960 randomized matrix differential comparisons.
- 512 AES encryption and decryption comparisons against JCA.
- All 11 AES-128 round keys verified against NIST test vectors.
- AES-GCM known-answer decryption verification.
- Nonce, ciphertext, and authentication tag tampering detection.
- Incorrect key and AAD rejection.

The status and cryptographic endpoints are verified with MockMvc and manual
local HTTP requests. Crypto API tests cover text and arbitrary binary data,
empty and maximum-sized inputs, nonce randomization, invalid keys, tampering,
incorrect AAD, malformed requests, encoded fields and decoded workloads.
[Embedded HTTP tests](docs/TESTING.md#request-size-and-workload-verification)
also exercise body limits, rejection order and recovery. Mockito slice
tests verify decoded arguments and user ID propagation, rejection before
service invocation, and generic HTTP 500 mapping. OpenAPI tests check metadata,
operation summaries and tags, schemas, required fields, size limits, Base64
encoding, error codes, executable examples, and bearer security contracts.
These tests are not full specification conformance tests or browser E2E tests.

Security integration tests exercise the actual JWT encoder, decoder and
security filter chain, including missing, malformed, tampered and expired
tokens, incorrect issuer/audience, missing expiration, invalid subject,
nonexistent users, stateless requests and default-deny authorization.
Real MariaDB tests verify registration and login, V2/V3 migrations, foreign
keys, operation ownership, stable pagination, cross-user isolation, spoofed
user IDs, empty history, statistics, and newly recorded crypto operations.

MockMvc does not open a real TCP connection. Database integration tests use
isolated MariaDB Testcontainers and the same Flyway migrations as development.
The test database is named `cryptoflow_test`; destructive test cleanup checks
that name. The development Compose database is not used by the tests.
Manual local checks confirmed JWT-protected requests, preservation of six
legacy anonymous records during migration, correct ownership of new records,
and Swagger login/authorize/crypto/dashboard flows. Phase 6.1 exercised
shared cryptographic components, registration races, authenticated
persistence, thread reuse, read snapshots and rollback. Sustained load
testing and broader security auditing remain future work.

### Backend Code Coverage (JaCoCo)

JaCoCo 0.8.16 is configured in the root `pom.xml`:

- The `prepare-agent` execution at Maven's `initialize` phase attaches
  the coverage agent to the test JVM through Surefire.
- The `report` execution at the `verify` phase generates HTML and XML
  reports from the execution data.
- The normal Maven build collects coverage for the existing backend
  unit and integration tests without changing the test count.
- The `benchmark` profile sets `jacoco.skip=true`, keeping coverage
  instrumentation and reporting separate from JMH execution.

#### Phase 6.5 local coverage and benchmark compatibility

The [standard build](docs/TESTING.md#phase-65-jacoco-results) reached
**96.28% lines** and **91.88% branches** on 2026-12-29. Both Maven profiles
passed the same 769 cases. [JMH compatibility](docs/TESTING.md#jmh-compatibility)
covered 5/5 discovered methods and 12/12 smoke configurations. Regenerating
the dashboard data from 36 archived configurations and 360 observations
produced identical bytes. The archived performance results remain unchanged.

#### Phase 6.4 local coverage and benchmark compatibility

The 2026-12-28 standard build reached **96.23% lines** and **91.50% branches**.
See the [JaCoCo counters](docs/TESTING.md#phase-64-jacoco-results).
The [benchmark profile](docs/TESTING.md#jmh-compatibility) passed the same
685 cases. Discovery found five methods and all 12 smoke configurations
completed. The archived measurements and regenerated dataset stayed unchanged.

#### Phase 6.3 local coverage and benchmark compatibility

The 2026-12-27 standard build reported **96.07% lines** and **91.26% branches**.
See the [six JaCoCo counters](docs/TESTING.md#phase-63-jacoco-results).
The benchmark profile passed the same 658 cases. Discovery found five
methods. All 12 [compatibility smoke configurations](docs/TESTING.md#jmh-compatibility)
completed with the three protected datasets unchanged.

#### Phase 6.2 local coverage and benchmark compatibility

On 2026-12-25 the standard build reached **95.99% line coverage** and
**91.22% branch coverage**. See the [JaCoCo counters](docs/TESTING.md#phase-62-jacoco-results).
The benchmark profile passed the same 564 cases. All five JMH methods were
discoverable and all 12 smoke configurations completed without changing
archived results. Neither repeated tests nor smoke runs increase the inventory.

#### Phase 6.1 local coverage and benchmark compatibility

On 2026-12-25, **95.43% line coverage** and **84.00% branch coverage**
exceeded the 90% and 80% JaCoCo gates. Coverage was 96.20% for
instructions, 84.91% for complexity, 93.51% for methods and 100.00% for
classes. See the [coverage counters](docs/TESTING.md#phase-61-jacoco-results).

The benchmark profile also passed 324/324 tests. JMH listed all five
methods and completed 12 short configurations (six matrix and six AES).
These checks establish runner compatibility. The
[archived benchmark results](benchmarks/BENCHMARKS.md) remain the performance reference.

#### Initial coverage baseline

Measured from the supplied Phase 5 JaCoCo XML report following a successful
local regular build with 251 tests (0 failures, 0 errors, 0 skipped).
Percentages below are calculated from the exact counter totals and
rounded to two decimal places; the HTML summary can display whole
percentages differently.

| Counter | Covered | Missed | Total | Coverage |
|---|---:|---:|---:|---:|
| Instructions | 2,978 | 128 | 3,106 | 95.88% |
| Lines | 769 | 40 | 809 | 95.06% |
| Branches | 167 | 33 | 200 | 83.50% |
| Methods | 173 | 12 | 185 | 93.51% |
| Classes | 56 | 0 | 56 | 100.00% |
| Complexity | 242 | 43 | 285 | 84.91% |

The `crypto`, `crypto.aes`, `crypto.matrix`, `crypto.gcm`, and
`validation` packages recorded 100% instruction and branch coverage.
The service, security, and configuration packages contain 31 of the 33
uncovered branches (17, 8, and 6 respectively), providing useful targets
for future authentication, authorization, error handling, and configuration
tests. Complexity is JaCoCo's covered/missed cyclomatic complexity counter,
not a count of independent tests.

Coverage is a measure of executed code, not a proof of correctness,
cryptographic security, or complete API behavior. Class coverage means that
each reported executable class was exercised, not that every method or
branch was covered. The baseline covers instrumented backend Java code,
not React/TypeScript, database internals, third-party dependencies, or
the experimental performance of the application.

#### Compatibility verification

The following table records the original Phase 5 checks.

| Check | Reported result |
|---|---|
| Existing backend suite with coverage enabled | 251/251 passed |
| HTML and XML coverage reports | Generated |
| JMH profile compatibility | 5/5 passed |
| Benchmark-profile clean build | Passed; existing tests retained |
| Coverage execution data and report absent from clean benchmark build | Passed |
| JMH runner and benchmark listing | Passed |
| Short AES benchmark smoke run | Passed |

The short benchmark smoke run validates execution only; it is not a new
formal performance experiment. Archived benchmark results remain the
reference dataset. Generated reports and execution data are build artifacts
under `target/`, not source files. Step 5.6 enforces 90% line and 80%
branch coverage through the JaCoCo check goal at verify. See
[Automated Quality Gates and Branch Protection](#automated-quality-gates-and-branch-protection).

See [Generate Backend Coverage Reports](#generate-backend-coverage-reports)
for commands.

### Frontend Unit Testing and Coverage (Vitest)

Step 6.5 passed 330 tests in 17 files. [V8 coverage](docs/TESTING.md#step-65-vitest-v8-results)
remained at 88.24% statements, 86.56% branches, 81.36% functions and
88.20% lines. All four gates passed.

Step 6.4 passed 325 cases in 17 files. Two new authentication recovery
tests account for the increase. The [V8 results](docs/TESTING.md#step-64-vitest-v8-results)
matched Step 6.3 across all four metrics.

Step 6.3 passed 323 cases in 17 files. The new client and hook tests
cover request encoding, errors, cooldowns and controlled polling. The
[V8 report](docs/TESTING.md#step-63-vitest-v8-results) showed 88.24%
statements, 86.56% branches, 81.36% functions and 88.20% lines.

Step 5.2 adds Vitest 5.1.2 and `@vitest/coverage-v8` 5.1.2 as development
dependencies. The initial Step 5.2 Vitest configuration used the Node
test environment, discovered `src/utils/**/*.test.ts`, and scoped
coverage to utility source files. Step 5.3 expands test discovery and
coverage as described below. These tests do not require a running browser,
Spring Boot, or MariaDB. The TypeScript and production Vite configurations
remain unchanged.

| Source module | Passing tests | Statements | Branches | Functions | Lines |
|---|---:|---:|---:|---:|---:|
| `encoding.ts` | 31 | 100% | 100% | 100% | 100% |
| `cryptoValidation.ts` | 34 | 100% | 100% | 100% | 100% |
| `formatters.ts` | 20 | 100% | 100% | 100% | 100% |
| **Total (three utility modules)** | **85** | **100%** | **100%** | **100%** | **100%** |

The local final coverage run reported three passing test files, 85/85
passing tests and a total duration of 263 ms (individual test file timings
9 ms for encoding, 65 ms for validation, and 6 ms for formatting). These
are observations of one test execution, not application performance benchmarks.

The tests cover all 256 byte values, canonical padded and unpadded Base64,
malformed Base64 and noncanonical encodings, UTF-8 byte lengths, multilingual
text, emoji, BOM preservation, invalid Unicode and invalid UTF-8. Crypto
validation tests check the exact 16-byte AES key, required plaintext and its
65,536-byte limit, 28–65,564-byte payload bounds (including distinct decoded
lengths with the same Base64 length), optional AAD and its 4,096-byte limit,
normalization, and secure-context requirements. Key generation uses a
deterministic Web Crypto mock that verifies interaction and output shape,
not cryptographic randomness or actual encryption. Formatting tests cover
US English numeric formatting, local and equivalent offset timestamps,
invalid dates, percentage rounding, and zero denominators.

| Verification | Reported result |
|---|---|
| Frontend unit suite | 85/85 passed |
| Utility coverage | 100% statements, branches, functions and lines |
| Production build and ESLint | Passed |
| Coverage artifact ignore rules | Verified |
| Frontend feature source, backend and archived JMH data | Unchanged in reported Git diff |

The original 100% baseline applies only to the three utility modules.
The Step 5.2 merge was confirmed as PR #46 (`61b5575`); these 85 cases
also pass within the current expanded suite.

### Frontend Component Integration Testing (React Testing Library and MSW)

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
authorization are not established by these mocked tests. Step 6.3 added
47 JobsPage and component cases alongside 84 client and hook cases.
The [frontend guide](frontend/README.md#frontend-component-and-integration-testing)
describes controlled cancellation and conflict coverage. Step 6.4 added
[registration and login overload checks](frontend/README.md#step-64-overload-compatibility-tests)
to `AuthIntegration.test.tsx`, bringing it to 29 cases at that milestone.
Step 6.5 added [HTTP 413 recovery tests](frontend/README.md#step-65-request-size-compatibility-tests),
bringing AuthIntegration to 31 and CryptoForm to 33. The following table
records the original eight files at Step 5.3.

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

#### Expanded frontend coverage baseline

Step 5.3 broadens the V8 coverage scope to `src/**/*.{ts,tsx}`, excluding
test/spec files, `src/test/**`, `src/types/**`, and `src/data/**`.
The Step 5.3 V8 report shows:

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

Phase 5 local verification: 192/192 frontend tests reported passing,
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

See [Run Frontend Automated Tests](#run-frontend-automated-tests) for
reproduction commands and [frontend README](frontend/README.md) for
the frontend test layout and usage.

### Browser End-to-End Testing (Playwright)

Step 5.4 installs `@playwright/test` 1.66.1 and Chromium. Unlike the
Vitest/jsdom/MSW suites, these tests use an actual Chromium browser,
the React application, the real Spring Boot HTTP API, JWT authentication,
Flyway migrations and MariaDB persistence. API requests used to seed
synthetic users/operations also go through the real backend.

Step 6.5.6 passed all 87 existing tests in eight Chromium specs. The new
413 evidence comes from backend HTTP and frontend MSW tests. No Playwright
413 cases were added.

The following inventory reflects the Step 6.3.7 local run. Step 6.4.6
passed the same 87 cases in an [isolated Chromium run](docs/TESTING.md#isolated-browser-e2e).

| Spec (relative to `frontend/e2e/`) | Passing tests | Verification |
|---|---:|---|
| `smoke.spec.ts` | 2 | Status API via proxy and homepage connectivity |
| `public-routes.spec.ts` | 22 | Public navigation, static benchmarks, not-found route, protected routes and unauthenticated API rejection |
| `authentication.spec.ts` | 14 | Registration validation, duplicate username, login/profile, JWT header, SPA redirects, logout, reload and browser storage |
| `crypto.spec.ts` | 16 | Key generation/visibility, ASCII and Unicode round trips, distinct nonce samples, input rejection, wrong key/AAD, tampering, form cleanup and statistics |
| `dashboard-history.spec.ts` | 12 | Empty/populated views, distribution, latest five operations, server-side pagination, page size reset, refresh and metadata scope |
| `user-isolation.spec.ts` | 6 | Per-user statistics and history, pagination, account switching, separate browser contexts and operation ownership |
| `jobs.spec.ts` | 3 | Matrix submissions, results, filtering, pagination, refresh, logout and owner isolation |
| `responsive.spec.ts` | 12 | Navigation, cards/table, overflow and Jobs at 320, 390, 768 and 1440 CSS pixels |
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
above; no new JaCoCo percentages or timing measurements are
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

See [Run Playwright E2E Tests](#run-playwright-e2e-tests) for environment setup
and execution commands.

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

### Automated Quality Gates and Branch Protection

Step 5.6 turns coverage reporting into build-time enforcement and makes
successful CI a condition of merging a pull request targeting `main`.
The existing test suites remain unchanged. The positive integration run
was reported passing the 251 backend, 192 frontend and 75 Playwright
tests (518 automated tests across three suites).

#### Coverage thresholds

| Scope | Metric | Phase 5 measured baseline | Minimum |
|---|---|---:|---:|
| Backend (JaCoCo) | Line coverage | 95.06% | 90% |
| Backend (JaCoCo) | Branch coverage | 83.50% | 80% |
| Frontend (Vitest/V8) | Statements | 75.35% | 70% |
| Frontend (Vitest/V8) | Branches | 76.98% | 70% |
| Frontend (Vitest/V8) | Functions | 62.84% | 60% |
| Frontend (Vitest/V8) | Lines | 75.53% | 70% |

These are the previously documented local baselines, not newly measured
CI percentages. JaCoCo checks the entire Maven module (`BUNDLE`);
Vitest checks the existing frontend coverage scope globally
(`perFile: false`, `autoUpdate: false`). The thresholds are initial
quality standards, not security guarantees or complete test coverage.

#### Backend lifecycle and enforcement

The root `pom.xml` retains the existing JaCoCo agent and report executions.
The new `enforce-coverage-thresholds` execution invokes the `check` goal
at `verify` after report generation. It uses `haltOnFailure=true` and
`COVEREDRATIO` limits for `LINE` and `BRANCH`:

```xml
<jacoco.minimum.line.coverage>0.90</jacoco.minimum.line.coverage>
<jacoco.minimum.branch.coverage>0.80</jacoco.minimum.branch.coverage>
```

Run full verification from the repository root:

```powershell
.\mvnw.cmd clean verify
```

Even if all tests pass, Maven fails at the coverage check if a limit is
not met. The existing `benchmark` profile sets `jacoco.skip=true`, keeping
the agent, report and check separate from JMH. E2E packaging uses
`-DskipTests clean package`, which intentionally does not reach `verify`;
the independent Backend Tests job must still pass.
`mvnw test` alone does not run the full quality gate. Missing execution
data can cause JaCoCo to skip the check; CI therefore verifies nonempty
coverage files as well.

For local negative verification only, after a successful regular
`clean verify` and before any clean benchmark/package build removes the
execution data, temporarily increase the limits on the command line:

```powershell
.\mvnw.cmd "-Djacoco.minimum.line.coverage=1.00" "-Djacoco.minimum.branch.coverage=1.00" "jacoco:check@enforce-coverage-thresholds"
$LASTEXITCODE
.\mvnw.cmd "jacoco:check@enforce-coverage-thresholds"
```

The first check should fail, and the second should pass using the
configured defaults. This local technique does not edit tracked
thresholds or replace full CI. Do not reduce thresholds or use skip
flags to circumvent required verification.

#### Frontend lifecycle and enforcement

The new configuration in `frontend/vitest.config.ts` is:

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

`npm run test:coverage` runs Vitest with V8 coverage and fails if any
global coverage minimum is not satisfied. Ordinary `npm test` remains
a test-only command, and browser E2E execution is a separate suite.
Test discovery, coverage includes/excludes, and report formats are retained.
See [frontend quality-gate instructions](frontend/README.md#frontend-coverage-quality-gates)
for reproduction commands.

#### CI coverage-file verification

The existing job names, triggers, and test commands remain unchanged.
Backend Tests adds `Verify backend coverage files` immediately after
Maven verification and requires nonempty:

- `target/jacoco.exec`
- `target/site/jacoco/index.html`
- `target/site/jacoco/jacoco.xml`

Frontend Checks adds `Verify frontend coverage files` immediately
after Vitest coverage execution and requires nonempty (relative to
`frontend/`):

- `coverage/index.html`
- `coverage/coverage-final.json`
- `coverage/lcov.info`

Both Bash checks test each path with `-s`, produce an error annotation
and exit 1 on a missing or empty file. They guard against absent report
output, rather than recalculating or duplicating thresholds in YAML.
The clean Maven build and fresh hosted runner limit stale-report reuse.
The existing diagnostic uploads and 14-day retention remain unchanged.
No E2E job change is needed for the coverage gates.

#### Main branch protection

A classic rule targeting exactly `main` was created in the repository's
Branches settings. The intended single-maintainer policy is:

| Setting | Value |
|---|---|
| Branch name pattern | `main` |
| Require pull request before merging | Enabled |
| Required human review approvals | Disabled / 0 |
| Require passing status checks | Enabled |
| Require branches up to date before merging | Enabled |
| Required GitHub Actions checks | Backend Tests; Frontend Checks; Playwright E2E Tests |
| Require conversation resolution | Enabled |
| Require linear history | Enabled (compatible with squash merge) |
| Do not allow bypassing above settings | Enabled |
| Allow force pushes / deletions | Disabled |
| Lock branch | Disabled |

Repository-side protection is not installed by cloning this repository
or merging `ci.yml`. New repositories and forks must configure it
independently. Human approvals are deliberately not mandatory for
the single maintainer. The rule does not protect disposable feature
branches from ordinary cleanup. Both failed coverage gates independently
blocked PR merging as reported. Direct-push, force-push and deletion
rejection are intended policy behaviors, not separately exercised
against main in this verification. Administrators with permission
to edit repository rules can still change the policy.

#### Verification record

| Stage | Reported result |
|---|---|
| Step 5.6.2 Backend gate | 6/6: normal check, reports, expected failure, recovery, JMH compatibility, E2E packaging |
| Step 5.6.3 Frontend gate | 6/6: normal check, reports, expected failure, recovery, ordinary tests, build/lint |
| Step 5.6.4 CI integration | 6/6: both gates, both report checks, E2E, artifacts |
| Step 5.6.5 Branch protection | Rule targeting main created |
| Step 5.6.6 Backend-only negative probe | Temporary 100% backend thresholds caused Backend CI failure; PR showed Merging is blocked |
| Step 5.6.6 Frontend-only negative probe | Backend thresholds restored; temporary 100% frontend thresholds caused Frontend CI failure; PR showed Merging is blocked |
| Final recovery and merge | PR #54 squash-merged as `6a75919`; feature branch removed and main synchronized. Final local regressions confirmed official gates pass. |

The deliberate failure probes must not be merged with elevated
thresholds still present. These acceptance checks verify enforcement
infrastructure and are not new functional test cases. Application
source, test suites and archived JMH results are outside the change
scope. Keep required job contexts stable or update the repository
rule if job names change. Quality gates do not replace further
error-path tests, code review, security verification, benchmarking
or deployment controls.

### Frontend Verification

| Check | Reported Result |
|---|---|
| Local development server and browser rendering | Passed |
| TypeScript compilation and Vite production build | Passed |
| ESLint | Passed |
| Git ignore rules for `node_modules/` and `dist/` | Verified |
| Tailwind CSS and Lucide React rendering | Passed |
| Manual routing checks (including not-found page) | 9/9 passed |
| Post-merge routing build and ESLint | Passed |
| Routing dependency reinstall (`npm ci`) | Passed |
| API integration production build and ESLint | Passed (reported) |
| Status API through Vite proxy and browser | Production preview HTTP 200 and refresh reported passing in Step 4.10 |
| Backend availability and recovery | Homepage error observed with backend unavailable; status recovered after startup (reported). Dashboard/history stop-and-retry previously passed |
| Post-merge API integration npm ci, build and lint | Passed |
| Authentication manual checks | 19/19 passed (redirect verified in Step 4.10) |
| Unauthenticated access | 4/4 passed |
| Registration | 4/4 passed |
| Login and authenticated navigation | 5/5 passed (initially 4/5; resolved in Step 4.10) |
| Logout and browser storage | 4/4 passed |
| Simulated session expiry and rejected-token HTTP 401 | 2/2 passed |
| Temporary test code removal and normal login | Reported successful |
| Subsequent layout production build (includes authentication code) | Passed (471 ms Vite build) |
| Layout ESLint | Passed |
| Public layout | 4/4 passed |
| Workspace layout | 6/6 passed |
| Authentication regression | 3/3 passed |
| Responsive design | 3/3 passed |
| Layout integration total | 16/16 passed |
| Post-merge layout npm ci, build and ESLint | Passed (381 ms Vite build; npm audit reported 0 vulnerabilities) |
| Dashboard rendering and empty state | 4/4 passed |
| API and data verification | 5/5 passed |
| Loading, error, and retry | 3/3 passed |
| Authentication and user isolation | 3/3 passed |
| Dashboard responsive design | 2/2 passed |
| Dashboard integration total | 17/17 passed |
| Dashboard production build | Passed (513 ms Vite build) |
| Dashboard ESLint | Passed |
| Post-merge dashboard npm ci, build and ESLint | Passed (474 ms Vite build; npm audit reported 0 vulnerabilities) |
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
| History rendering and API verification | 4/4 passed |
| Server-side pagination | 6/6 passed |
| History loading, error, and retry | 4/4 passed |
| History authentication and user isolation | 4/4 passed |
| History responsive design | 2/2 passed |
| History integration total | 20/20 passed |
| History production build | Passed (reported) |
| History ESLint | Passed (reported) |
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
| Lazy loading verification | 3/3 passed |
| Public routes and authentication | 5/5 passed |
| Workspace functionality | 6/6 passed |
| Navigation and session management | 4/4 passed |
| Responsive design (final regression) | 2/2 passed |
| Final frontend integration total | 20/20 passed |
| Optimization production build | Passed (422 ms Vite build) |
| Optimization ESLint | Passed |
| Default chunk-size warning | Absent |

Responsive checks were performed using browser viewport/device emulation, not a full physical-device or cross-browser compatibility suite. Post-merge layout verification was reported successful.

The reported dashboard checks used real local AES-GCM API calls: four successful encryptions and two successful decryptions, yielding totals of 6/4/2, distribution percentages of 66.7%/33.3%, and five recent operations in newest-first order. A second test account displayed zero operations. Switching back restored the original account's data; logout prevented access. Stopping Spring Boot produced HTTP 502 through the Vite proxy; the dashboard displayed an error without logging out and recovered after the backend restarted and retry was selected. Responsive checks used browser device emulation. These checks are manual integration verification, not an automated suite or comprehensive security audit.

The dashboard build generated a 718.54 kB minified JavaScript chunk (218.86 kB gzip), up from 343.32 kB (110.72 kB gzip) after the layout merge. Dashboard PR #34 was squash-merged as `f88ee4f`; post-merge npm ci, Recharts 3.11.3, build (474 ms), ESLint and branch cleanup were verified, with zero vulnerabilities reported by npm audit. The post-merge dashboard bundle was 718.51 kB (218.85 kB gzip); Vite reported a chunk-size warning above 500 kB but completed successfully. Bundle analysis, lazy loading, and code splitting were subsequently completed in Step 4.10. The encryption/decryption build and ESLint were reported passing, but its exact bundle size and build duration were not supplied.

The reported 30 manual encryption/decryption checks cover ASCII and Unicode round trips (including Chinese and emoji), optional AAD, two distinct nonces for repeated identical inputs, key visibility and clipboard, invalid Base64 and key lengths, and empty inputs. Boundary checks cover 65,536-byte plaintext and 4,096-byte AAD, rejecting one byte above each limit; a 65,564-byte payload decrypts successfully, while a 65,565-byte payload is rejected even though both Base64 strings have 87,420 characters. Wrong keys, wrong AAD, tampered ciphertext and tampered tags return HTTP 400 with `DECRYPTION_FAILED` and do not increase successful-operation counts. Tests also cover duplicate submissions during an active request, stale results, navigation/logout cleanup, browser storage, protected routes, and dashboard refresh on return. The reported local scenario finishes with 17 successful operations (10 encryptions, 7 decryptions), with the latest five metadata records returned by the history API. Full history UI testing is recorded in the history milestone below. Responsive checks use browser emulation; these are not automated tests, a comprehensive security audit, or cross-browser/physical-device validation. Request cancellation is implemented; Step 5.3 verifies dashboard/history abort signals on unmount, while dedicated crypto cancellation and broader race-condition tests remain planned. Encryption/decryption PR #36 was squash-merged as `bb0a9ba`; the reported branch cleanup confirmed a clean `main` synchronized with `origin/main`. Post-merge build and lint output was not supplied separately.

The reported 20 manual history checks used the existing local backend. The primary test account had 17 successful operations (10 encryptions, 7 decryptions). With size 5, the four pages contain 5, 5, 5 and 2 records; size 10 yields 10 and 7; sizes 20, 50 and 100 each yield one page. Checks covered numbered and directional navigation, disabled boundary buttons, page-size reset, refresh preserving pagination, and no redundant statistics requests on page changes. API responses, metadata ordering, local timestamps, dashboard navigation and omission of sensitive fields were checked.

Slow-network emulation, stopping and restarting Spring Boot, and blocking each API independently in DevTools verified loading, error and recovery behavior. Retry reloads both endpoints. The second test account initially showed an empty history, then gained one successful encryption; the first account retained its 17 operations. Session switching, protected routes and page re-entry were checked. Responsive checks used browser device emulation and horizontal-overflow checks, not physical-device or cross-browser testing. These are reported manual checks, not a comprehensive security audit or automated test suite. Exact history build duration and bundle size were not supplied. History PR #38 was squash-merged as `d9c6835`; clean `main` and branch cleanup were confirmed. Separate post-merge build and lint output was not supplied.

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

The previously outstanding authenticated login/register redirect check was
reported passing during Step 4.10's production-preview navigation regression
using same-document browser history. Authentication manual acceptance is now
19/19; the later redirect check is also part of the 20/20 final frontend
regression checks. Direct URL entry or reload resets the in-memory session
and is not a valid way to test an authenticated redirect. The expiry check temporarily shortened the frontend session deadline; it did not wait for actual server-side JWT expiry. The HTTP 401 check used an intentionally invalid current session token against the real backend. Temporary test code was removed and normal login was reported successful.

### Frontend optimization verification and bundle measurements

The [Step 6.5 production build](frontend/README.md#step-65-local-bundle-observations)
retained all eight lazy-loaded pages, including an independent JobsPage.
TypeScript and Vite passed. ESLint reported zero errors and zero warnings.

The [Step 6.4 build](frontend/README.md#step-64-local-bundle-observations)
retained eight lazy-loaded pages and an independent JobsPage chunk.

For Step 6.3, see the [entry, JobsPage and largest chunk sizes](frontend/README.md#step-63-local-bundle-observations).
The measurements below document the earlier optimization work.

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

The 251 backend tests were unchanged during frontend-only development and
were rerun successfully during Step 5.1 with JaCoCo enabled. Step 5.2
added 85 frontend utility unit tests; Step 5.3 adds 107 component and
integration tests. Step 5.4 added 75 Playwright tests and reconfirmed the
251 backend and 192 Vitest tests. Step 5.5 automated all three suites in
GitHub Actions (518 tests at that point across separate jobs). Build and lint
checks are not substitutes for automated tests.

## Performance Benchmarking

CryptoFlow uses Java Microbenchmark Harness (JMH) to measure
execution time and allocation cost, separately from JUnit
correctness testing. The `benchmark` Maven profile enables the
JMH source set and builds an executable benchmark JAR.

### Fixed-Matrix Repeated Evaluation

The main experiment prepares a fixed circulant matrix once per
trial and reuses its prepared representation while cycling through
256 pre-generated input vectors. Both strategies receive the same
matrix and vector pool for each dimension. Matrix preparation and
random input generation are excluded from the measured evaluation;
vector selection is included.

| Matrix Size | Naive (µs/op) | Dynamic (µs/op) | Speedup |
|---|---:|---:|---:|
| 4 x 4 | 0.138 | 0.085 | 1.61x |
| 16 x 16 | 2.374 | 0.793 | 2.99x |
| 64 x 64 | 23.256 | 8.283 | 2.81x |
| 256 x 256 | 361.659 | 75.305 | 4.80x |
| 512 x 512 | 1,330.017 | 283.944 | 4.68x |

Speedup is the ratio of Naive to Dynamic mean execution time.
Across the five tested dimensions, Dynamic reduced repeated
matrix evaluation time by 38.07% to 79.18%, with a maximum
observed speedup of **4.80x at N = 256**.

### Preparation and Amortization

The benchmark suite measures three distinct matrix workloads:

- `preparation`: matrix preparation only.
- `evaluation`: repeated multiplication using a prepared matrix.
- `endToEnd`: matrix preparation followed by one multiplication.

Dynamic has higher preparation and allocation costs, which can
be amortized by reusing the same prepared matrix. At N = 4,
Dynamic was slower in the measured single-use workload (0.65x)
but faster in repeated evaluation (1.61x).

For K evaluations, the estimated average cost per multiplication
is `P / K + E`. This is a model based on separate measurements,
not a measured batch-size sweep. An exact break-even point has
not been established. Allocation per operation measures allocation
traffic, not retained prepared-matrix size or peak heap usage.

### Experimental AES-128 Performance

| Operation | Naive (ns/op) | Dynamic (ns/op) | JCA (ns/op) |
|---|---:|---:|---:|
| Encrypt | 3,253.741 | 3,230.380 | 11.004 |
| Decrypt | 3,402.355 | 3,249.095 | 10.979 |

- Dynamic decryption reduced mean execution time by 4.50%.
- Dynamic encryption reduced mean execution time by 0.72%, but
  the JMH-reported error intervals overlap, so no clear encryption
  speedup was established.
- Dynamic allocates about 4,144 B/op versus 2,704 B/op for Naive
  in the experimental AES benchmarks.
- JCA is a mature reference implementation, not a like-for-like
  comparison of the two matrix multiplication strategies.

AES measurements use a fixed 16-byte test block and initialized
ciphers, excluding key preparation. JCA uses `AES/ECB/NoPadding`
solely as a single-block benchmark reference, not as a secure
application encryption mode. These measurements do not evaluate
AES-GCM performance.

### Benchmark Methodology

| Parameter | Configuration |
|---|---|
| CPU | AMD Ryzen 7 8700G |
| OS | Windows 11 Pro (build 26300) |
| JDK | Eclipse Temurin 21.0.13.1 LTS |
| JMH | 1.37 |
| Mode | AverageTime |
| Threads | 1 |
| JVM forks | 2 |
| Warm-up | 3 iterations x 1 second per fork |
| Measurement | 5 iterations x 1 second per fork |
| Matrix dimensions | 4, 16, 64, 256, 512 |
| Vector pool | 256 per dimension |
| Random seed | 42 + matrix size |
| Profiling | GC allocation metrics |
| Configurations | 30 matrix + 6 AES |

Results apply to the current Java implementations, selected inputs,
JVM, hardware, and single-threaded benchmark workloads. They do not
establish general AES acceleration, application throughput, or
production security. Matrix performance measurements cover circulant
matrices only; correctness tests cover both circulant and Toeplitz
matrices. The benchmark source was uncommitted at measurement time;
see the report for source-version tracking limitations.

### Detailed Results

The public frontend `/benchmarks` route presents the archived results and
modeled analysis; it does not execute new benchmark workloads.

- [Benchmark Report](benchmarks/BENCHMARKS.md)
- [Raw Matrix Results (JSON)](benchmarks/results/matrix-results.json)
- [Raw AES Results (JSON)](benchmarks/results/aes-results.json)

See [Run Performance Benchmarks](#run-performance-benchmarks)
for reproduction commands.

## Current Tech Stack

| Category | Technology |
|---|---|
| Backend Language | Java 21 |
| Frontend Language | TypeScript 6.0.3 |
| Frontend | React 19.3.1, React DOM 19.3.1 |
| Frontend Build Tool | Vite 8.4.2 |
| Frontend Toolchain | Node.js 26.15.0, npm 11.21.3 |
| Frontend Linting | ESLint 10.17.0 |
| Frontend Unit Testing | Vitest 5.1.2 |
| Frontend Code Coverage | @vitest/coverage-v8 5.1.2 |
| Frontend Component Testing | @testing-library/react 16.3.3, @testing-library/dom 10.4.2 |
| Frontend Interaction / DOM Assertions | @testing-library/user-event 14.6.15, @testing-library/jest-dom 8.0.0 |
| Frontend DOM Environment | jsdom 31.3.0 |
| Frontend HTTP Mocking | MSW 3.0.11 |
| Browser E2E Testing | @playwright/test 1.66.1, Chromium |
| Continuous Integration | GitHub Actions, Ubuntu 24.04 |
| Quality Gates | JaCoCo and Vitest thresholds; required status checks and GitHub branch protection |
| Frontend Routing | React Router 8.5.4 |
| UI Styling | Tailwind CSS 4.3.5, @tailwindcss/vite 4.3.5 |
| Icons | Lucide React 1.91.0 |
| HTTP Client | Axios (version locked in `frontend/package-lock.json`) |
| Charts | Recharts 3.11.3 |
| Browser cryptographic utilities | Web Crypto API, TextEncoder/TextDecoder, Base64 |
| Build Tool | Maven |
| Build Reproducibility | Maven Wrapper |
| Backend | Spring Boot 4.2.0, Spring MVC |
| Web Server | Embedded Apache Tomcat |
| JSON Serialization | Jackson 3 |
| Authentication and Authorization | Spring Security, OAuth2 Resource Server (JWT), BCrypt, HS256 |
| Request Validation | Jakarta Bean Validation, Hibernate Validator |
| API Documentation | Springdoc OpenAPI 3.2.1, OpenAPI 3.1, Swagger UI |
| Database | MariaDB 11.4 LTS (11.4.14 verified locally) |
| Persistence | Spring Data JPA, Hibernate ORM, MariaDB Connector/J, HikariCP |
| Database Migration | Flyway 12.11.0 |
| Local Database Environment | Docker, Docker Compose |
| Testing | JUnit Jupiter, Spring Boot Test, MockMvc, Mockito, JsonPath, Testcontainers |
| Backend Code Coverage | JaCoCo 0.8.16 |
| Performance Benchmarking | JMH 1.37 |
| Version Control | Git |
| Repository Hosting | GitHub |

## Planned Tech Stack

| Category | Technology |
|---|---|
| Continuous delivery / deployment | GitHub Actions (planned) |
| Application Containerization | Docker |
| Reverse Proxy | Nginx |
| Container Orchestration | Kubernetes |
| Kubernetes Package Management | Helm |
| GitOps | ArgoCD |
| Service Mesh (Optional) | Istio |
| Metrics and Monitoring | Prometheus, Grafana |

## Project Structure

```text
cryptoflow/
├── .github/
│   └── workflows/
│       └── ci.yml
├── docs/
│   ├── ASYNC_JOBS.md
│   ├── CONCURRENCY.md
│   └── TESTING.md
├── frontend/
│   ├── e2e/
│   │   ├── helpers/
│   │   │   ├── auth.ts
│   │   │   ├── crypto.ts
│   │   │   ├── jobs.ts
│   │   │   └── operations.ts
│   │   ├── smoke.spec.ts
│   │   ├── public-routes.spec.ts
│   │   ├── authentication.spec.ts
│   │   ├── crypto.spec.ts
│   │   ├── dashboard-history.spec.ts
│   │   ├── jobs.spec.ts
│   │   ├── user-isolation.spec.ts
│   │   └── responsive.spec.ts
│   ├── scripts/
│   │   └── generate-benchmark-data.mjs
│   ├── src/
│   │   ├── data/
│   │   │   └── benchmarkResults.ts
│   │   ├── api/
│   │   │   ├── client.ts
│   │   │   ├── errors.ts
│   │   │   ├── statusApi.ts
│   │   │   ├── authApi.ts
│   │   │   ├── cryptoApi.ts
│   │   │   ├── jobApi.ts
│   │   │   ├── jobErrors.ts
│   │   │   └── userApi.ts
│   │   ├── types/
│   │   │   ├── api.ts
│   │   │   ├── auth.ts
│   │   │   ├── crypto.ts
│   │   │   ├── jobs.ts
│   │   │   └── user.ts
│   │   ├── components/
│   │   │   ├── AuthForm.tsx
│   │   │   ├── AuthIntegration.test.tsx
│   │   │   ├── BackendStatus.tsx
│   │   │   ├── BackendStatus.test.tsx
│   │   │   ├── Breadcrumbs.tsx
│   │   │   ├── PageLoading.tsx
│   │   │   ├── PagePlaceholder.tsx
│   │   │   ├── WorkspaceHeader.tsx
│   │   │   ├── WorkspaceSidebar.tsx
│   │   │   ├── benchmarks/
│   │   │   │   └── ComparisonChart.tsx
│   │   │   ├── crypto/
│   │   │   │   ├── CryptoForm.tsx
│   │   │   │   └── CryptoForm.test.tsx
│   │   │   ├── dashboard/
│   │   │   │   ├── StatCard.tsx
│   │   │   │   ├── OperationDistribution.tsx
│   │   │   │   └── RecentActivity.tsx
│   │   │   ├── jobs/ (form, filters, list, status badge, details and pagination)
│   │   │   └── history/
│   │   │       ├── OperationTable.tsx
│   │   │       └── Pagination.tsx
│   │   ├── contexts/
│   │   │   ├── AuthContext.ts
│   │   │   └── AuthProvider.tsx
│   │   ├── hooks/
│   │   │   ├── useAuth.ts
│   │   │   ├── useDashboard.ts
│   │   │   ├── useJobs.ts
│   │   │   ├── useJobActions.ts
│   │   │   ├── useJobPolling.ts
│   │   │   └── useOperationHistory.ts
│   │   ├── layouts/
│   │   │   ├── PublicLayout.tsx
│   │   │   └── WorkspaceLayout.tsx
│   │   ├── pages/
│   │   │   ├── HomePage.tsx
│   │   │   ├── LoginPage.tsx
│   │   │   ├── RegisterPage.tsx
│   │   │   ├── DashboardPage.tsx
│   │   │   ├── DashboardPage.test.tsx
│   │   │   ├── EncryptPage.tsx
│   │   │   ├── DecryptPage.tsx
│   │   │   ├── HistoryPage.tsx
│   │   │   ├── HistoryPage.test.tsx
│   │   │   ├── JobsPage.tsx
│   │   │   ├── JobsPage.test.tsx
│   │   │   ├── BenchmarksPage.tsx
│   │   │   └── NotFoundPage.tsx
│   │   ├── routes/
│   │   │   ├── AppRoutes.tsx
│   │   │   └── ProtectedRoute.tsx
│   │   ├── test/
│   │   │   ├── setup.ts
│   │   │   └── mocks/
│   │   │       ├── handlers.ts
│   │   │       ├── jobHandlers.ts
│   │   │       └── server.ts
│   │   ├── utils/
│   │   │   ├── cryptoValidation.ts
│   │   │   ├── cryptoValidation.test.ts
│   │   │   ├── encoding.ts
│   │   │   ├── encoding.test.ts
│   │   │   ├── formatters.ts
│   │   │   └── formatters.test.ts
│   │   ├── App.tsx
│   │   ├── index.css
│   │   └── main.tsx
│   ├── .gitignore
│   ├── index.html
│   ├── package.json
│   ├── package-lock.json
│   ├── vite.config.ts
│   ├── vite.e2e.config.ts
│   ├── vitest.config.ts
│   ├── playwright.config.ts
│   ├── eslint.config.js
│   ├── tsconfig.json
│   ├── tsconfig.app.json
│   ├── tsconfig.node.json
│   └── README.md
├── .mvn/
├── e2e/
│   └── application.properties
├── src/
│   ├── main/
│   │   ├── resources/
│   │   │   ├── application.properties
│   │   │   └── db/migration/
│   │   │       ├── V1__create_crypto_operations.sql
│   │   │       ├── V2__create_users.sql
│   │   │       └── V3__add_user_id_to_crypto_operations.sql
│   │   └── java/
│   │       └── io/github/bagpiper1458/cryptoflow/
│   │           ├── CryptoFlowApplication.java
│   │           ├── Main.java
│   │           ├── config/
│   │           │   ├── AuthenticationResourceProperties.java
│   │           │   ├── CryptoConfiguration.java
│   │           │   ├── JobExecutionConfiguration.java
│   │           │   ├── JobProperties.java
│   │           │   ├── OpenApiConfiguration.java
│   │           │   ├── OpenApiSecurityConfiguration.java
│   │           │   ├── JwtConfiguration.java
│   │           │   ├── PasswordConfiguration.java
│   │           │   └── SecurityConfiguration.java
│   │           ├── controller/
│   │           │   ├── StatusController.java
│   │           │   ├── CryptoController.java
│   │           │   ├── AuthController.java
│   │           │   ├── JobController.java
│   │           │   └── UserQueryController.java
│   │           ├── dto/
│   │           │   ├── StatusResponse.java
│   │           │   ├── auth/ (registration and login DTOs)
│   │           │   ├── job/ (matrix request, submission, page and status DTOs)
│   │           │   ├── user/ (profile DTO)
│   │           │   ├── crypto/
│   │           │   │   ├── EncryptRequest.java
│   │           │   │   ├── EncryptResponse.java
│   │           │   │   ├── DecryptRequest.java
│   │           │   │   ├── DecryptResponse.java
│   │           │   │   ├── OperationResponse.java
│   │           │   │   ├── OperationHistoryResponse.java
│   │           │   │   └── OperationStatisticsResponse.java
│   │           │   └── error/
│   │           │       └── ApiErrorResponse.java
│   │           ├── entity/
│   │           │   ├── CryptoOperation.java
│   │           │   ├── OperationType.java
│   │           │   └── User.java
│   │           ├── job/ (executor, registry, service, processor, list query and immutable job types)
│   │           ├── repository/
│   │           │   ├── CryptoOperationRepository.java
│   │           │   └── UserRepository.java
│   │           ├── exception/
│   │           │   ├── JobApiError.java
│   │           │   ├── JobExceptionHandler.java
│   │           │   ├── InvalidCryptoInputException.java
│   │           │   ├── GlobalExceptionHandler.java
│   │           │   ├── AuthExceptionHandler.java
│   │           │   ├── AuthenticationCapacityExceededException.java
│   │           │   ├── DuplicateUsernameException.java
│   │           │   ├── InvalidCredentialsException.java
│   │           │   └── InvalidRegistrationException.java
│   │           ├── security/
│   │           │   ├── BoundedJsonRequest.java
│   │           │   ├── JsonRequestSizeFilter.java
│   │           │   ├── JobGlobalRateLimitFilter.java
│   │           │   ├── JobRateLimiter.java
│   │           │   ├── JobRequestFilter.java
│   │           │   ├── JwtTokenService.java
│   │           │   ├── UserJwtAuthenticationConverter.java
│   │           │   └── SecurityErrorHandler.java
│   │           ├── service/
│   │           │   ├── CryptoService.java
│   │           │   ├── AuthService.java
│   │           │   ├── LoginService.java
│   │           │   ├── PasswordWorkLimiter.java
│   │           │   └── UserQueryService.java
│   │           ├── validation/
│   │           │   ├── CryptoApiLimits.java
│   │           │   ├── JobListQueryParser.java
│   │           │   ├── MatrixJobRequestParser.java
│   │           │   └── CryptoInputDecoder.java
│   │           └── crypto/
│   │               ├── GaloisField.java
│   │               ├── matrix/
│   │               │   ├── MatrixMultiplier.java
│   │               │   ├── PreparedMatrix.java
│   │               │   ├── NaiveMatrixMultiplier.java
│   │               │   ├── DynamicMatrixMultiplier.java
│   │               │   └── MatrixValidation.java
│   │               ├── aes/
│   │               │   ├── AesSBox.java
│   │               │   ├── AesState.java
│   │               │   ├── AesKeySchedule.java
│   │               │   ├── MixColumns.java
│   │               │   └── ExperimentalAes128.java
│   │               └── gcm/
│   │                   └── AesGcmCipher.java
│   ├── test/
│   │   ├── resources/
│   │   │   └── application.properties
│   │   └── java/
│   │       └── io/github/bagpiper1458/cryptoflow/
│   │           ├── MainTest.java
│   │           ├── config/
│   │           │   ├── AuthenticationResourceConfigurationTest.java
│   │           │   ├── CryptoConfigurationTest.java
│   │           │   ├── JobExecutionConfigurationTest.java
│   │           │   └── MariaDbTestConfiguration.java
│   │           ├── controller/
│   │           │   ├── AuthenticationResourceIntegrationTest.java
│   │           │   ├── DatabaseResourceLifecycleIntegrationTest.java
│   │           │   ├── ResourceIsolationConcurrencyTest.java
│   │           │   ├── JsonRequestBoundaryIntegrationTest.java
│   │           │   ├── JsonRequestHttpIntegrationTest.java
│   │           │   ├── StatusControllerTest.java
│   │           │   ├── CryptoErrorHandlingTest.java
│   │           │   ├── CryptoControllerIntegrationTest.java
│   │           │   ├── CryptoControllerMockTest.java
│   │           │   ├── JobControllerTest.java
│   │           │   ├── JobApiIntegrationTest.java
│   │           │   ├── JobListingIntegrationTest.java
│   │           │   ├── JobCancellationIntegrationTest.java
│   │           │   ├── JobHttpTransportIntegrationTest.java
│   │           │   ├── OpenApiDocumentationTest.java
│   │           │   ├── CryptoPersistenceIntegrationTest.java
│   │           │   ├── UserRegistrationIntegrationTest.java
│   │           │   ├── UserLoginIntegrationTest.java
│   │           │   ├── UserQueryIntegrationTest.java
│   │           │   ├── UserRegistrationConcurrencyIntegrationTest.java
│   │           │   ├── CryptoConcurrencyIntegrationTest.java
│   │           │   ├── UserQueryConcurrencyIntegrationTest.java
│   │           │   └── TransactionRollbackConcurrencyIntegrationTest.java
│   │           ├── job/ (executor, service, listing, cancellation, concurrency, quotas and shutdown tests)
│   │           ├── repository/
│   │           │   ├── CryptoOperationRepositoryTest.java
│   │           │   ├── CryptoOperationOwnershipTest.java
│   │           │   └── UserRepositoryTest.java
│   │           ├── security/
│   │           │   ├── JsonRequestSizeFilterTest.java
│   │           │   ├── JobRateLimiterTest.java
│   │           │   ├── JobRequestFilterTest.java
│   │           │   ├── JobRouteProtectionIntegrationTest.java
│   │           │   ├── SecurityIntegrationTest.java
│   │           │   └── AuthenticationConcurrencyIntegrationTest.java
│   │           ├── service/
│   │           │   ├── CryptoServiceTest.java
│   │           │   └── PasswordWorkLimiterTest.java
│   │           ├── validation/
│   │           │   ├── JobListQueryParserTest.java
│   │           │   ├── MatrixJobRequestParserTest.java
│   │           │   └── CryptoInputDecoderTest.java
│   │           └── crypto/
│   │               ├── GaloisFieldTest.java
│   │               ├── matrix/
│   │               │   ├── MatrixMultiplierContractTest.java
│   │               │   ├── NaiveMatrixMultiplierTest.java
│   │               │   ├── DynamicMatrixMultiplierTest.java
│   │               │   ├── MatrixMultiplierDifferentialTest.java
│   │               │   └── MatrixMultiplierConcurrencyTest.java
│   │               ├── aes/
│   │               │   ├── MixColumnsTest.java
│   │               │   ├── AesStateTest.java
│   │               │   ├── AesKeyScheduleTest.java
│   │               │   ├── ExperimentalAes128Test.java
│   │               │   └── ExperimentalAes128ConcurrencyTest.java
│   │               └── gcm/
│   │                   ├── AesGcmCipherTest.java
│   │                   └── AesGcmCipherConcurrencyTest.java
│   └── jmh/
│       └── java/
│           └── io/github/bagpiper1458/cryptoflow/benchmark/
│               ├── MatrixMultiplicationBenchmark.java
│               └── Aes128Benchmark.java
├── benchmarks/
│   ├── BENCHMARKS.md
│   └── results/
│       ├── matrix-results.json
│       └── aes-results.json
├── .env.example
├── compose.yaml
├── compose.e2e.yaml
├── .gitattributes
├── .gitignore
├── mvnw
├── mvnw.cmd
├── pom.xml
└── README.md
```

## Roadmap

### Phase 1 — Project Initialization

- [x] Java development environment
- [x] Maven project initialization
- [x] JUnit testing infrastructure
- [x] Maven Wrapper
- [x] Git repository initialization

### Phase 2 — Cryptographic Core and Performance Benchmarking

- [x] GF(2^8) arithmetic
- [x] Exhaustive finite-field verification
- [x] Structured matrix multiplication interfaces
- [x] Naive matrix multiplication baseline
- [x] Recursive Dynamic Multiplication
- [x] Randomized matrix differential testing
- [x] AES MixColumns integration with interchangeable strategies
- [x] AES state transformations
- [x] AES-128 key expansion
- [x] Experimental AES-128 encryption and decryption
- [x] NIST known-answer testing
- [x] JCA differential testing
- [x] JCA AES-GCM authenticated encryption
- [x] Authentication failure and tampering tests
- [x] JMH benchmarking infrastructure
- [x] Matrix multiplication performance benchmarks
- [x] Fixed-matrix repeated evaluation benchmarks
- [x] AES-128 performance benchmarks
- [x] Memory allocation analysis
- [x] Amortized preparation cost analysis
- [x] JSON result export
- [x] Benchmark result documentation

### Phase 3 — Backend Engineering

- [x] Spring Boot project integration
- [x] Executable application JAR and embedded web server
- [x] Initial REST status endpoint and response DTO
- [x] Spring MVC integration tests with MockMvc
- [x] Cryptographic service layer
- [x] Encryption and decryption REST APIs
- [x] Layered architecture
- [x] Dependency Injection
- [x] Request validation
- [x] Global exception handling for cryptographic API errors
- [x] Comprehensive crypto API tests with MockMvc and Mockito
- [x] API documentation with OpenAPI and Swagger UI
- [x] OpenAPI metadata, endpoint and schema documentation
- [x] Automated OpenAPI contract and executable example tests
- [x] MariaDB integration
- [x] Initial operation metadata schema design
- [x] Database migration with Flyway
- [x] Spring Data JPA entities and repositories
- [x] Hibernate schema validation
- [x] Successful operation metadata persistence
- [x] Isolated MariaDB repository and API integration tests
- [x] Persistence failure handling
- [x] Authentication and authorization with Spring Security
- [x] User registration, BCrypt password hashing, and JWT login
- [x] User accounts and user-owned operation history
- [x] Personal profile, paginated history, and statistics APIs
- [x] User isolation and security integration testing
- [x] Security error handling and Swagger bearer authentication
- [x] Final backend verification for local development

### Phase 4 — Frontend Development

- [x] React and TypeScript project initialization
- [x] Vite development server and initial CryptoFlow page
- [x] Dependency lockfile, production build, and ESLint verification
- [x] Frontend architecture and routing
- [x] Tailwind CSS design tokens and Lucide React icons
- [x] Shared application layout, navigation, and not-found page
- [x] Manual verification of nine route scenarios
- [x] Frontend authentication and protected routes
- [x] In-memory JWT session, profile retrieval, logout, and expiry/401 handling
- [x] 19/19 manual authentication checks passed
- [x] Authenticated login/register redirect manually verified in Step 4.10
- [x] Separate public and authenticated workspace layouts
- [x] Responsive sidebar navigation, workspace header, and breadcrumbs
- [x] Layout production build, ESLint, and 16 manual integration checks
- [x] Encryption and decryption interface
- [x] Base64/UTF-8 utilities, input validation, and secure random key generation
- [x] Shared crypto form, result display, clipboard, and request cleanup
- [x] Encryption/decryption production build, ESLint, and 30 manual integration checks
- [x] Algorithm benchmarking dashboard
- [x] Archived JMH data generator and public matrix/AES benchmark visualizations
- [x] Amortization, memory allocation and methodology analysis
- [x] Benchmark dashboard production build, ESLint, and 24 manual integration checks
- [x] Backend API client, typed endpoint wrappers, and Vite proxy
- [x] Landing-page status component and shared API error normalization
- [x] Production preview status API and refresh acceptance checks
- [x] Backend unavailable status display and dashboard/history recovery verification
- [x] Authentication interface and authentication-aware navigation
- [x] Personal profile and user statistics dashboard
- [x] Recharts operation distribution and recent activity (latest five)
- [x] Dashboard loading, error, empty, refresh and retry states
- [x] Dashboard production build, ESLint, and 17 manual integration checks
- [x] Full operation history and server-side pagination
- [x] History page size selection, responsive table and mobile records
- [x] History independent loading, error, empty, refresh and retry states
- [x] History production build, ESLint, and 20 manual integration checks
- [x] Final scoped cross-feature manual regression checks (20/20 passed)
- [x] Frontend bundle analysis and route-based code splitting
- [x] Route-level Suspense fallback and production preview verification
- [x] Optimization PR merge and post-merge verification (#42)

### Phase 5 — Testing Infrastructure and CI/CD

This checklist preserves the Phase 5 handoff. The later
[Phase 6.1 verification](docs/TESTING.md#phase-61-local-verification) includes a separate JMH run.

- [x] Backend unit testing with JUnit and Mockito
- [x] MariaDB integration testing with Testcontainers
- [x] Step 5.1 — JaCoCo backend code coverage reporting (HTML and XML)
- [x] Step 5.1 — Establish initial coverage baseline; existing 251 tests pass
- [x] Step 5.1 — Isolate coverage from JMH profile; 5/5 compatibility checks
- [x] Step 5.1 — Pull request merge and post-merge verification (#44)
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
- [ ] Dedicated error/recovery and cancellation race-condition regression coverage
- [x] Step 5.6.1 — Quality-gate planning and coverage baseline verification
- [x] Step 5.6.2 — Backend JaCoCo coverage enforcement and compatibility (6/6)
- [x] Step 5.6.3 — Frontend Vitest coverage enforcement and compatibility (6/6)
- [x] Step 5.6.4 — CI quality-gate integration and coverage-file verification (6/6)
- [x] Step 5.6.5 — Classic branch protection for main and required CI checks
- [x] Step 5.6.6 — Independent backend and frontend failure probes block PR merging
- [x] Step 5.6.7 — Quality gates and branch protection squash merge (PR #54, `6a75919`), branch cleanup and synchronized main
- [ ] Targeted additional coverage improvements and error-path regression tests
- [x] Step 5.7.2 — Backend final regression (251/251; JaCoCo gates passed)
- [x] Step 5.7.3 — Frontend final regression (192/192; V8 gates, build and lint passed)
- [x] Step 5.7.4 — Full-stack E2E final regression (75/75, developer-reported)
- [ ] Step 5.7.5 — Confirm final JMH smoke execution record (earlier compatibility passed)
- [x] Step 5.7.6 — Comprehensive testing documentation ([guide](docs/TESTING.md))
- [ ] Step 5.7.7 — Final documentation PR CI, squash merge and post-merge verification
- [ ] Continuous delivery pipeline

### Phase 6 — Concurrency and System Design

- [x] Step 6.1 — [Concurrency and thread-safety implementation and local verification](docs/CONCURRENCY.md)
  - [x] Audit cryptographic state and backend request ownership
  - [x] Verify concurrent registration, cryptographic reuse, API persistence and authentication
  - [x] Verify statistics, history, transaction snapshots and rollback isolation
  - [x] Run the combined concurrency suite (73/73) and backend regression (324/324)
  - [x] Verify JaCoCo gates and JMH compatibility (5 methods, 12 smoke configurations)
- [x] Step 6.2 — [Asynchronous job processing implementation and local verification](docs/ASYNC_JOBS.md)
  - [x] Submit bounded matrix verification jobs and poll owner-scoped status and results
  - [x] Enforce job request size, workload bounds, rate limits, quotas and shutdown handling
  - [x] Verify 831 distinct tests, six coverage gates and JMH compatibility locally
- [x] Step 6.3 — [Job status management implementation and local verification](frontend/README.md#matrix-job-management)
  - [x] List, filter and paginate owner-scoped matrix jobs
  - [x] Cancel queued jobs with confirmed queue removal
  - [x] Integrate the protected Matrix Jobs workspace and controlled polling
  - [x] Verify 1,068 distinct automated tests, six coverage gates and JMH compatibility locally
- [x] Step 6.4 — [Application Resource Management](docs/CONCURRENCY.md#step-64-password-work-admission) implementation and local verification
  - [x] Share bounded BCrypt capacity between registration and login
  - [x] Verify overload handling, permit recovery and [cross-workload boundaries](docs/CONCURRENCY.md#cross-workload-resource-boundaries)
  - [x] Verify 1,097 distinct tests, six coverage gates and JMH compatibility locally
- [x] Step 6.5 — [Request Size & Workload Limits](docs/CONCURRENCY.md#step-65-request-size-and-workload-boundaries) implementation and local verification
  - [x] Bound authentication and cryptographic JSON bodies before MVC binding
  - [x] Preserve decoded workload limits and existing Job admission semantics
  - [x] Verify fixed-length and chunked boundaries, rejection precedence and recovery
  - [x] Verify 1,186 distinct tests, six coverage gates and JMH compatibility locally
  - [ ] Complete documentation, pull request and GitHub Actions verification (AC-44)
- [ ] Step 6.6 — Performance & Load Testing
- [ ] Step 6.7 — Scalability & Reliability

### Phase 7 — Cloud-native Deployment

- [ ] Docker containerization
- [x] Docker Compose local database environment
- [ ] Docker Compose full application environment
- [ ] Nginx reverse proxy
- [ ] Kubernetes deployment
- [ ] Helm charts
- [ ] ArgoCD GitOps deployment

### Phase 8 — Monitoring and Observability

- [ ] Application health checks
- [ ] Structured logging
- [ ] Application metrics
- [ ] Prometheus integration
- [ ] Grafana dashboards
- [ ] Resource and performance monitoring
- [ ] Alerting
- [ ] Istio service mesh (optional)

## Getting Started

### Prerequisites

- JDK 21
- Git
- Running Docker Engine (Docker Desktop with Linux containers on Windows)
- Docker Compose for the local development database
- Node.js 26 and npm 11 (for the frontend; locally verified versions above)

Maven does not need to be installed separately because
the project includes Maven Wrapper.

### Clone the Repository

```bash
git clone https://github.com/bagpiper1458/cryptoflow.git
cd cryptoflow
```

### Run the React Frontend

From the repository root, install the locked frontend dependencies and start
Vite. The page shell can render without the backend, but its status
component will indicate a connection error if Spring Boot is unavailable.
For live integration, start MariaDB and Spring Boot from the repository root
using the instructions below, in a separate terminal.

Windows (PowerShell):

```powershell
cd frontend
npm.cmd ci
npm.cmd run dev
```

Linux / macOS:

```bash
cd frontend
npm ci
npm run dev
```

Open http://127.0.0.1:5173/. The development server uses a fixed loopback
address and strict port 5173. Stop the server
with Ctrl+C, then run the following from `frontend/` to verify the build:

```bash
npm run build
npm run lint
```

On Windows PowerShell, use `npm.cmd run build` and `npm.cmd run lint`.
The production assets are generated in `frontend/dist/`. Return to the
repository root before running Maven or Docker Compose commands.
See [frontend documentation](frontend/README.md) for details.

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

With Vite and Spring Boot running, verify the proxy from another terminal:

```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:5173/api/v1/status" -Method Get
```

Expect `application: CryptoFlow` and `status: UP`. The browser Network tab
should show a successful status request. Stop only Spring Boot, refresh the
status using the page button, and verify the error state. Restart Spring Boot
and retry to verify recovery. Production frontend hosting is not yet configured.

Open `/register` to create a local test account, then sign in at `/login`.
Successful login retrieves the user profile and opens the dashboard. Use
the workspace sidebar to access protected routes. Use the Benchmarks or Back
to Home links to visit public pages; the public Dashboard link returns to the
workspace without losing the session. Refreshing clears the session.
The dashboard loads personal statistics and recent activity after sign-in.
Use the page Refresh button to reload dashboard data without resetting the
in-memory session. New accounts have an empty state. See the frontend README
for authentication and dashboard verification details.

To exercise the browser encryption service, open `/encrypt`, generate a test key or supply a valid Base64 AES-128 key, enter UTF-8 plaintext and optional AAD, and submit. Copy the resulting payload and retain the key and AAD separately before navigating to `/decrypt`. Supply the same key, payload and AAD to recover the original text. Return to the dashboard to verify updated counts and recent metadata. Use test data only; do not put keys or plaintext into saved notes, logs, or screenshots.

Open `/history` from the sidebar or the dashboard recent activity link. Verify the latest metadata, change Rows per page, navigate across pages, and use the page Refresh button. New accounts show an empty state. See the frontend README for the history verification details.

Open `/jobs` from **RESEARCH**, submit the default verification, inspect
its details and change the status filter. A small job can finish before
the first refresh. Only queued jobs offer cancellation.

Open `/benchmarks` to view the archived matrix and AES performance results.
This public route works even when Spring Boot and MariaDB are stopped.

### Run Frontend Automated Tests

From the repository root, install locked frontend dependencies and run the
utility (Node) and component integration (jsdom/MSW) test suites. Neither
requires the Vite development server, Spring Boot, or MariaDB.

Windows (PowerShell):

```powershell
cd frontend
npm.cmd ci
npm.cmd test
npm.cmd run test:coverage
Start-Process (Resolve-Path coverage/index.html).Path
```

Linux / macOS:

```bash
cd frontend
npm ci
npm test
npm run test:coverage
```

Use `npm run test:watch` (Windows: `npm.cmd run test:watch`) for interactive
watch mode. The coverage command writes `coverage/index.html`,
`coverage/coverage-final.json` and `coverage/lcov.info` in the frontend
directory. These generated artifacts are not committed. See the
[latest V8 coverage](docs/TESTING.md#step-65-vitest-v8-results)
and [frontend README](frontend/README.md) for scope and results.

The suites can also be run individually, for example:
```powershell
npm.cmd test -- src/pages/HistoryPage.test.tsx
```

### Configure Secrets and Start the Local Database

Create a local `.env` file with two distinct development-only passwords
and a randomly generated Base64-encoded 32-byte JWT signing secret.
Do not commit `.env`. The `.env.example` file documents the required variables.

Windows (PowerShell):

```powershell
if (-not (Test-Path .env)) {
    @(
        "MARIADB_PASSWORD=$([guid]::NewGuid().ToString('N'))"
        "MARIADB_ROOT_PASSWORD=$([guid]::NewGuid().ToString('N'))"
    ) | Set-Content -Path .env -Encoding ascii
}
if (-not (Select-String -Path .env -Pattern '^JWT_SECRET_BASE64=' -Quiet)) {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    Add-Content -Path .env -Value "JWT_SECRET_BASE64=$([Convert]::ToBase64String($bytes))" -Encoding ascii
}
```

Linux / macOS (requires OpenSSL):

```bash
umask 077
if [ ! -f .env ]; then
    printf 'MARIADB_PASSWORD=%s\nMARIADB_ROOT_PASSWORD=%s\n' \
        "$(openssl rand -hex 16)" "$(openssl rand -hex 16)" > .env
fi
if ! grep -q '^JWT_SECRET_BASE64=' .env; then
    printf '\nJWT_SECRET_BASE64=%s\n' "$(openssl rand -base64 32)" >> .env
fi
```

Alternatively, copy `.env.example` and fill all three variables with nonempty
values. If the JWT entry already exists but is empty or invalid, replace that
entry with a freshly generated Base64 encoding of exactly 32 random bytes.
Keep existing database credentials when upgrading an initialized volume.
Do not reuse the test-only JWT key or share local secrets. Replacing the
signing secret invalidates previously issued tokens.

```bash
docker compose config --quiet
docker compose up -d
docker compose ps
```

Wait until the MariaDB service is healthy. The Compose service publishes
`127.0.0.1:3306` and stores data in the named `mariadb-data` volume.
The application database and non-root user are both named `cryptoflow`.

Use `docker compose stop` to stop the database, or `docker compose down`
to remove its container and network while retaining the named volume.
**Do not use `docker compose down -v` unless you intend to delete all local
database data.** Initial database passwords are set when the data directory
is initialized; changing `.env` does not automatically rotate existing credentials.

### Run Playwright E2E Tests

This isolated local stack requires Docker Engine/Compose, JDK 21, Maven
Wrapper, Node.js/npm and Chromium installed by Playwright. Do not use the
normal development database or real credentials. Use separate terminals
for the backend and Playwright runner.

| Layer | E2E address or identity | Development default |
|---|---|---|
| Vite | `http://127.0.0.1:5174` | `127.0.0.1:5173` |
| Spring Boot | `http://127.0.0.1:8081` | `127.0.0.1:8080` |
| MariaDB host port | `127.0.0.1:3307` | `127.0.0.1:3306` |
| Database and application DB user | `cryptoflow_e2e` | `cryptoflow` |
| Compose project | `cryptoflow-e2e` | Normal development Compose project |

#### 1. Create local E2E credentials and start MariaDB

Run from the repository root (Windows PowerShell). The following example
generates random, test-only values only if the ignored file does not exist.
Keep the file when retaining the database volume; changing its database
passwords does not automatically reset an existing MariaDB volume.

```powershell
function New-E2ERandomBase64 {
    $bytes = New-Object byte[] 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
        [Convert]::ToBase64String($bytes)
    } finally {
        $rng.Dispose()
    }
}

if (-not (Test-Path .env.e2e)) {
    @(
        "E2E_MARIADB_PASSWORD=$(New-E2ERandomBase64)"
        "E2E_MARIADB_ROOT_PASSWORD=$(New-E2ERandomBase64)"
        "E2E_JWT_SECRET_BASE64=$(New-E2ERandomBase64)"
    ) | Set-Content .env.e2e -Encoding ascii
}

$e2eEnv = @{}
Get-Content .env.e2e | ForEach-Object {
    if ($_ -match '^(E2E_[A-Z0-9_]+)=(.+)$') {
        $e2eEnv[$Matches[1]] = $Matches[2]
    }
}
$env:E2E_MARIADB_PASSWORD = $e2eEnv["E2E_MARIADB_PASSWORD"]
$env:E2E_MARIADB_ROOT_PASSWORD = $e2eEnv["E2E_MARIADB_ROOT_PASSWORD"]
$env:E2E_JWT_SECRET_BASE64 = $e2eEnv["E2E_JWT_SECRET_BASE64"]

if (-not $env:E2E_MARIADB_PASSWORD -or
    -not $env:E2E_MARIADB_ROOT_PASSWORD -or
    -not $env:E2E_JWT_SECRET_BASE64) {
    throw "Missing E2E credentials."
}

docker compose -p cryptoflow-e2e --env-file .env.e2e -f compose.e2e.yaml up -d --wait --wait-timeout 180
docker compose -p cryptoflow-e2e --env-file .env.e2e -f compose.e2e.yaml ps
```

Do not print or commit `.env.e2e`. The credential variable names include
digits, so the loading pattern deliberately allows digits and preserves
the Base64 padding.

#### 2. Build and start the E2E backend

In the same root terminal, with the E2E environment variables loaded:

```powershell
.\mvnw.cmd "-DskipTests" package
java -jar target/cryptoflow-0.1.0-SNAPSHOT-app.jar "--spring.config.location=classpath:/application.properties,file:./e2e/application.properties" --server.address=127.0.0.1 --server.port=8081 --spring.datasource.url=jdbc:mariadb://127.0.0.1:3307/cryptoflow_e2e --spring.datasource.username=cryptoflow_e2e
```

The separate `e2e/application.properties` is intended to configure the E2E
data source, Flyway, JWT secret and schema validation. Verify the startup
log refers to the E2E database and the port is 8081. The E2E runner does
not start or shut down this JVM. Keep this terminal running.

#### 3. Install the browser and execute the suite

In a separate terminal at the repository root:

```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:8081/api/v1/status"
cd frontend
npm.cmd ci
npx.cmd playwright install chromium
npm.cmd run test:e2e
```

The expected complete result is 87 passing tests. Playwright starts
`vite.e2e.config.ts` on port 5174 and proxies `/api` to port 8081.
Ensure that port 5174 is available. Example focused and interactive runs:

```powershell
npm.cmd run test:e2e -- authentication.spec.ts
npm.cmd run test:e2e:headed
npm.cmd run test:e2e:ui
npx.cmd playwright show-report
```

The HTML report is stored under `frontend/playwright-report/`;
failure artifacts are stored under `frontend/test-results/`. Neither is
committed. Trace data may include disposable test credentials and keys.

#### 4. Final regression and safe shutdown

With the E2E backend running, run `npm.cmd run test:coverage`,
`node scripts/generate-benchmark-data.mjs`, `npm.cmd run build`,
`npm.cmd run lint`, and the complete `npm.cmd run test:e2e` from
`frontend/`. Then use Ctrl+C in the E2E JVM terminal before running
`.\mvnw.cmd clean verify` from the repository root (Docker still running)
to reconfirm the isolated JUnit/Testcontainers suite and regenerate the
JaCoCo report. Do not clean a running JAR on Windows.

When no longer needed, stop the isolated database using this repository-root
command after stopping the JVM:

```powershell
docker compose -p cryptoflow-e2e --env-file .env.e2e -f compose.e2e.yaml down
```

This removes the E2E container/network but keeps its named volume.
Do not add `-v` unless intentionally deleting the isolated E2E data.
Synthetic test accounts/operations remain in the E2E volume between runs;
do not delete or reset the normal development database.

The commands above describe the verified Windows workflow. On other
platforms, use equivalent environment-variable setup and `./mvnw`,
`npm` and `npx` commands; those platform-specific runs have not been
reported as verified.

### Build and Test

Keep Docker Engine running for the full test suite, including benchmark-profile
verification. Testcontainers starts its own temporary MariaDB containers and
uses dynamically allocated ports. The Compose development database and its
password and production JWT secret are not required for the tests. Test configuration uses a separate test-only signing key.

#### Windows (PowerShell)

```powershell
.\mvnw.cmd clean verify
```

#### Linux / macOS

```bash
./mvnw clean verify
```

### Run Tests Only

#### Windows (PowerShell)

```powershell
.\mvnw.cmd test
```

#### Linux / macOS

```bash
./mvnw test
```

### Generate Backend Coverage Reports

Run from the repository root with Docker Engine available for Testcontainers.
Stop the running Spring Boot application before a clean build, particularly
on Windows.

Windows (PowerShell):

```powershell
.\mvnw.cmd clean verify
Start-Process (Resolve-Path target/site/jacoco/index.html).Path
```

Linux / macOS:

```bash
./mvnw clean verify
```

Open `target/site/jacoco/index.html` in a browser to inspect coverage by
package, class, method, and source line.

| Generated artifact | Purpose |
|---|---|
| `target/jacoco.exec` | Binary coverage execution data |
| `target/site/jacoco/index.html` | Human-readable HTML report |
| `target/site/jacoco/jacoco.xml` | Machine-readable XML report; uploaded by CI |

The HTML/XML report and coverage quality gate execute at `verify`, so
`mvnw test` alone is not a complete report-generation or gate command. A clean benchmark-profile build
intentionally skips JaCoCo and removes the existing reports under
`target/`. Back up reports outside the repository before running it if
needed, or rerun a regular clean verify to regenerate them afterward.
Do not commit generated coverage artifacts.

### Run the Spring Boot Application

After a successful regular build, ensure the Compose database is healthy.
Docker Compose reads `.env` automatically, but a Java process launched on the
host does not. Load the application database password and JWT secret into
the same shell that will launch Spring Boot (do not print the values).

Windows (PowerShell, for the generated `.env` format):

```powershell
$env:MARIADB_PASSWORD = (Get-Content .env | Where-Object { $_ -match '^MARIADB_PASSWORD=' }) -replace '^MARIADB_PASSWORD=', ''
$env:JWT_SECRET_BASE64 = (Get-Content .env | Where-Object { $_ -match '^JWT_SECRET_BASE64=' }) -replace '^JWT_SECRET_BASE64=', ''
java -jar target/cryptoflow-0.1.0-SNAPSHOT-app.jar --server.address=127.0.0.1
```

Linux / macOS (for the generated `.env` format):

```bash
export MARIADB_PASSWORD="$(sed -n 's/^MARIADB_PASSWORD=//p' .env)"
export JWT_SECRET_BASE64="$(sed -n 's/^JWT_SECRET_BASE64=//p' .env)"
java -jar target/cryptoflow-0.1.0-SNAPSHOT-app.jar --server.address=127.0.0.1
```

On startup, Flyway applies pending migrations and Hibernate validates
entity mappings against the schema. A reachable database and valid credentials
and a valid JWT signing secret are required for normal application startup.

The embedded HTTP server starts on port 8080 by default. The command
above binds it to the loopback interface for local testing.
Keep this terminal running and open a second terminal for requests.

Alternatively, after loading both application secrets into the shell, start the application through Maven:

Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

Linux / macOS:

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.address=127.0.0.1
```

### Inspect Local Database Persistence

After making successful local crypto API requests, inspect the metadata:

```bash
docker compose exec mariadb mariadb -u cryptoflow -p cryptoflow
```

Enter the application database password when prompted. Run the following
inside the MariaDB client, not in the host PowerShell or shell:

```sql
SHOW TABLES;
SELECT version, description, success FROM flyway_schema_history;
SELECT id, username, created_at FROM users;
SELECT id, user_id, operation_type, created_at FROM crypto_operations ORDER BY id;
SELECT user_id, operation_type, COUNT(*) AS total
FROM crypto_operations
GROUP BY user_id, operation_type;
EXIT;
```

A successful encryption/decryption round trip adds one ENCRYPT and one
DECRYPT record owned by the authenticated user. Legacy anonymous rows have NULL user IDs. Failed authentication or invalid requests should not add
records. Timestamps are UTC; existing records may remain from earlier runs.
Do not edit an already applied migration to change the schema: add a new
versioned migration instead.

### Interactive API Documentation

After starting the application locally, open one of the following URLs:

| Resource | URL |
|---|---|
| Swagger UI | http://127.0.0.1:8080/swagger-ui.html |
| OpenAPI JSON | http://127.0.0.1:8080/v3/api-docs |
| OpenAPI YAML | http://127.0.0.1:8080/v3/api-docs.yaml |

The generated specification uses OpenAPI 3.1. The API title is
`CryptoFlow REST API`, and `info.version` is `v1`, which describes
the REST API version rather than the Maven application version.

Swagger UI groups endpoints into **Application Status**, **Authentication**,
**Cryptographic Operations**, **User Dashboard**, and **Asynchronous Jobs**.
The four job operations cover submission, listing, retrieval and queued
cancellation. The specification documents schemas, validation constraints,
Base64 encoding and handled error responses.

#### Authenticate and try the protected APIs in Swagger UI

1. Expand `POST /api/v1/auth/register` and create a local test account
   using a unique username and a development-only password.
2. Execute `POST /api/v1/auth/login` with the same credentials and copy
   the returned `accessToken` (without quotation marks).
3. Select **Authorize**, paste only the JWT (no `Bearer ` prefix),
   select **Authorize**, and close the dialog.
4. Execute `GET /api/v1/users/me` to verify the current profile.
5. Execute `POST /api/v1/crypto/encrypt` with the documented test input.
   Copy the resulting `payloadBase64`.
6. Execute `POST /api/v1/crypto/decrypt` using that payload and the
   same key and AAD. Verify that the returned Base64 plaintext matches
   the encryption input.
7. Check `GET /api/v1/crypto/operations` and `GET /api/v1/crypto/statistics`.
8. Select **Authorize → Logout** and confirm a protected request now
   returns HTTP 401. This clears the UI credential, not server-side token
   validity. Tokens expire after 900 seconds (subject to validation clock skew).

Use only synthetic data. Swagger UI and the browser may display passwords,
keys, tokens, and request/response values; do not share them.

The documented decryption example can also be executed independently:

```json
{
  "keyBase64": "AAECAwQFBgcICQoLDA0ODw==",
  "payloadBase64": "AAAAAAAAAAAAAAAAAbPrP/a3hs+R8AocD8fc8s6Mtm62l5uSsYueovywYLyzVQ==",
  "aadBase64": "Y3J5cHRvZmxvdy10ZXN0"
}
```

This fixed example uses a test-only key and nonce. It must not be
reused as a production encryption configuration. Real encryption
requests generate random nonces, so the returned payload will normally
be different. Use only non-sensitive test inputs: Swagger UI displays
request bodies, responses, and generated curl commands in the browser.

### REST API

Base URL: `http://127.0.0.1:8080` (local development only)

| Method | Path | Description | JWT | Success |
|---|---|---|---|---|
| GET | `/api/v1/status` | Basic application status | No | 200 |
| POST | `/api/v1/auth/register` | Create an account | No | 201 |
| POST | `/api/v1/auth/login` | Obtain a JWT access token | No | 200 |
| POST | `/api/v1/crypto/encrypt` | AES-128-GCM encryption | Yes | 200 |
| POST | `/api/v1/crypto/decrypt` | AES-128-GCM decryption | Yes | 200 |
| GET | `/api/v1/users/me` | Current user profile | Yes | 200 |
| GET | `/api/v1/crypto/operations` | Personal operation history | Yes | 200 |
| GET | `/api/v1/crypto/statistics` | Personal operation counts | Yes | 200 |
| POST | `/api/v1/jobs/matrix` | Submit a matrix verification job | Yes | 202 |
| GET | `/api/v1/jobs` | List owned jobs with status filtering and pagination | Yes | 200 |
| GET | `/api/v1/jobs/{jobId}` | Read an owned job and its available outcome | Yes | 200 |
| POST | `/api/v1/jobs/{jobId}/cancel` | Confirm queued cancellation or return a retained cancellation | Yes | 200 |

For [job request and response examples](docs/ASYNC_JOBS.md#5-rest-api-contracts),
use the **Asynchronous Jobs** group in Swagger UI. Poll the returned
`Location` with the same owner's credentials.

#### JSON Request Body Limits

The API has 12 operations, three public and nine JWT-protected, including
four Job operations. The security chain checks these four JSON POSTs
after authentication and authorization and before MVC binding.

| Endpoint | Maximum body size | Access |
|---|---:|---|
| `POST /api/v1/auth/register` | 4,096 bytes | Public |
| `POST /api/v1/auth/login` | 4,096 bytes | Public |
| `POST /api/v1/crypto/encrypt` | 393,216 bytes (384 KiB) | Bearer JWT |
| `POST /api/v1/crypto/decrypt` | 393,216 bytes (384 KiB) | Bearer JWT |

Send `application/json`. Omit `Content-Encoding` or use a single `identity`
value. Explicitly unsupported media or encoding returns 415 before the
size check. A declared length over the limit returns 413 without opening
the body stream. Otherwise the [bounded reader](docs/CONCURRENCY.md#bounded-json-request-processing)
checks the actual servlet body, including chunked input. Whitespace, escapes
and encoding overhead count. A body exactly at the limit passes the size
check only. JSON, field and workload validation still apply.

Missing credentials on protected routes or an invalid bearer token on
a public login request can produce 401 first. JWT validation may already
have queried the user repository. With compatible media and valid framing,
oversized malformed JSON returns 413 before parsing. Under-limit unreadable
JSON returns 400. See [error responses](#error-responses).

`POST /api/v1/jobs/matrix` keeps its [independent 4,096-byte cap](docs/ASYNC_JOBS.md#83-request-body-limits).
Accepted Job rate checks can consume budget before body rejection. The
four POSTs above do not consume Job budgets or reserve Job capacity.

#### Application Status

Windows (PowerShell):

```powershell
curl.exe -i http://127.0.0.1:8080/api/v1/status
```

Linux / macOS:

```bash
curl -i http://127.0.0.1:8080/api/v1/status
```

Expected response: HTTP 200 with `Content-Type: application/json`.

```json
{
  "application": "CryptoFlow",
  "status": "UP"
}
```

An anonymous POST to this endpoint or request to an unknown endpoint
returns HTTP 401 under the default-deny policy. An authenticated request
to an unlisted route is denied with HTTP 403.

The response is a basic liveness indicator, not a comprehensive
health or readiness check.

#### Authentication API Contract

Registration and login consume JSON with `username` and `password`.
The [4,096-byte limit](#json-request-body-limits) covers the whole request.
A size rejection skips password work, creates no user and issues no JWT.
It takes precedence over password capacity rejection.
Usernames contain 3–64 ASCII letters, digits, or underscores and are normalized
to lowercase. Registration requires at least 15 Unicode code points and at
most 72 UTF-8 bytes; NUL and malformed Unicode are rejected. BCrypt stores a
salted hash rather than the original password. Duplicate usernames return 409.
Successful registration returns `id`, `username`, and `createdAt` (UTC by
application convention). Login returns HTTP 200 with:

```json
{
  "accessToken": "<signed JWT>",
  "tokenType": "Bearer",
  "expiresIn": 900
}
```

Include `Authorization: Bearer <accessToken>` for all nine protected APIs.
When password work is admitted, unknown usernames and incorrect passwords
return the same generic 401 error. The access token is not a refresh token,
and client-side logout does not revoke it.

Both `POST /api/v1/auth/register` and `POST /api/v1/auth/login` validate
input and look up the username before [password admission](docs/CONCURRENCY.md#registration-and-login-lifecycle).
An existing username can trigger 409 before hashing. For login, both
stored and dummy hashes use the same capacity. If no slot is available,
the server immediately returns the following response.

```http
HTTP/1.1 503 Service Unavailable
Cache-Control: no-store
```

```json
{
  "code": "AUTH_SERVICE_UNAVAILABLE",
  "message": "The authentication service is temporarily unavailable. Please try again later."
}
```

The response omits `Retry-After` and `WWW-Authenticate`. It reveals no
account, credential or internal capacity details. A rejected registration
saves no user and a rejected login issues no JWT. Try again explicitly
later. The server cannot predict when a slot will become available.

#### Cryptographic API Contract

Both cryptographic endpoints require bearer authentication and consume and produce `application/json`.
All input fields are required strings using standard Base64 (the Java
basic decoder also accepts valid unpadded input). Empty plaintext and
AAD are supported. Base64 is an encoding, not a security mechanism.

| Field | Decoded length (bytes) | Maximum encoded characters |
|---|---:|---:|
| `keyBase64` | Exactly 16 | 24 |
| `plaintextBase64` | 0–65,536 | 87,384 |
| `payloadBase64` | 28–65,564 | 87,420 |
| `aadBase64` | 0–4,096 | 5,464 |

These application limits apply independently of the [393,216-byte JSON cap](#json-request-body-limits).
DTO validation checks required strings and encoded lengths. The controller
then checks Base64 syntax and decoded byte lengths before calling the
service. For example, 65,536 and 65,537 plaintext bytes both encode to
87,384 padded characters. Only the first fits the decoded limit.

Standard padded Base64 uses `4 × ceil(decoded bytes / 3)` characters.
At maximum field sizes, compact UTF-8 JSON with the field names above
uses 92,924 bytes for encryption (52 bytes of JSON overhead) or 92,958
for decryption (50 bytes of overhead). The larger example takes 371,836
bytes in UTF-32 with a four-byte BOM. More verbose representations of
the same inputs can exceed the body limit. The cap preserves the existing
AES-GCM workload sizes.

**POST /api/v1/crypto/encrypt**

Request (public test key, never use for real data):

```json
{
  "keyBase64": "AAECAwQFBgcICQoLDA0ODw==",
  "plaintextBase64": "SGVsbG8=",
  "aadBase64": ""
}
```

Response (schematic; the actual payload varies with the nonce):

```json
{
  "payloadBase64": "<Base64-encoded nonce, ciphertext, and tag>"
}
```

**POST /api/v1/crypto/decrypt**

Request (replace the placeholder with the actual encryption result):

```json
{
  "keyBase64": "AAECAwQFBgcICQoLDA0ODw==",
  "payloadBase64": "<payloadBase64 from encryption>",
  "aadBase64": ""
}
```

Response:

```json
{
  "plaintextBase64": "SGVsbG8="
}
```

The binary payload is `nonce || ciphertext || authentication tag`.
The same key and AAD must be supplied to decrypt it. Authentication
failure returns no plaintext. Successful crypto responses specify
`Cache-Control: no-store`.

#### User Dashboard API Contract

The user ID is derived exclusively from the validated JWT principal.
`GET /api/v1/users/me` returns `id`, `username` and `createdAt` (UTC instant).
`GET /api/v1/crypto/operations?page=0&size=20` returns:

```json
{
  "operations": [
    {"id": 8, "operationType": "DECRYPT", "createdAt": "2026-12-11T18:10:52.115509Z"}
  ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1,
  "hasNext": false
}
```

This is an illustrative response. Page is zero-based (0–10000), size is
1–100, and invalid values return 400. Ordering is `createdAt DESC, id DESC`.
A page beyond the available results returns an empty list. A user with no
operations receives zero totals. Other users and legacy anonymous rows are excluded.
`GET /api/v1/crypto/statistics` returns `totalOperations`, `encryptionCount`,
and `decryptionCount`. All three successful responses use `Cache-Control: no-store`.

#### Local Round-trip Example (Windows PowerShell)

Keep the loopback-bound application running in another terminal.
Use only synthetic data and the public test key shown below. This script
registers a fresh local account; it does not print the password or JWT.

```powershell
$baseUrl = "http://127.0.0.1:8080/api/v1"
$auth = @{
    username = "demo_$([guid]::NewGuid().ToString('N'))"
    password = "$([guid]::NewGuid().ToString('N'))"
} | ConvertTo-Json -Compress
$registered = Invoke-RestMethod -Uri "$baseUrl/auth/register" -Method Post -ContentType "application/json" -Body $auth -ErrorAction Stop
$login = Invoke-RestMethod -Uri "$baseUrl/auth/login" -Method Post -ContentType "application/json" -Body $auth -ErrorAction Stop
$headers = @{ Authorization = "Bearer $($login.accessToken)" }
$key = "AAECAwQFBgcICQoLDA0ODw=="
$plaintext = "Hello, CryptoFlow!"
$encoded = [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes($plaintext))
$body = @{ keyBase64 = $key; plaintextBase64 = $encoded; aadBase64 = "" } | ConvertTo-Json -Compress
$encrypted = Invoke-RestMethod -Uri "$baseUrl/crypto/encrypt" -Method Post -Headers $headers -ContentType "application/json" -Body $body -ErrorAction Stop
$decryptBody = @{ keyBase64 = $key; payloadBase64 = $encrypted.payloadBase64; aadBase64 = "" } | ConvertTo-Json -Compress
$decrypted = Invoke-RestMethod -Uri "$baseUrl/crypto/decrypt" -Method Post -Headers $headers -ContentType "application/json" -Body $decryptBody -ErrorAction Stop
$decoded = [System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($decrypted.plaintextBase64))
$decoded -ceq $plaintext
Invoke-RestMethod -Uri "$baseUrl/users/me" -Headers $headers
Invoke-RestMethod -Uri "$baseUrl/crypto/operations?page=0&size=1" -Headers $headers | ConvertTo-Json -Depth 10
Invoke-RestMethod -Uri "$baseUrl/crypto/statistics" -Headers $headers
```

Expected: `True`, the new user's profile, one item on the first page with two
total operations, and statistics of 2 total, 1 encryption and 1 decryption.
The payload is 46 bytes for this 18-byte plaintext (28 bytes of AES-GCM overhead).

#### Error Responses

See [job errors and backpressure](docs/ASYNC_JOBS.md#10-error-handling) for
cancellation conflicts, quota errors and rate-limit headers. The synchronous endpoints use the same
`code` and `message` structure for handled errors.

```json
{
  "code": "DECRYPTION_FAILED",
  "message": "Decryption authentication failed."
}
```

| HTTP status | Error code | Condition |
|---|---|---|
| 400 | `INVALID_CRYPTO_INPUT` | Invalid Base64 or decoded length |
| 400 | `VALIDATION_FAILED` | Invalid DTO fields or pagination parameters |
| 400 | `MALFORMED_REQUEST` | Unreadable request body |
| 400 | `DECRYPTION_FAILED` | AES-GCM message authentication failure |
| 400 | `INVALID_AUTHENTICATION_REQUEST` | Invalid bearer authentication request |
| 401 | `INVALID_CREDENTIALS` | Invalid username or password |
| 401 | `UNAUTHORIZED` | Missing or invalid access token |
| 403 | `FORBIDDEN` | Authorization denied |
| 409 | `USERNAME_ALREADY_EXISTS` | Duplicate normalized username |
| 413 | `REQUEST_TOO_LARGE` | Authentication or Crypto JSON body exceeds its endpoint limit |
| 415 | `UNSUPPORTED_REQUEST_MEDIA_TYPE` | Explicit rejection of unsupported media or content encoding |
| 500 | `AUTH_OPERATION_FAILED` | Handled data access, transaction or JWT encoding failure |
| 500 | `CRYPTO_OPERATION_FAILED` | Other checked cryptographic failures or handled persistence/transaction failures |
| 503 | `AUTH_SERVICE_UNAVAILABLE` | Registration or login cannot acquire a password slot |

These responses use fixed messages and `Cache-Control: no-store`.
They do not include rejected values or internal exception details.
Security-filter 401 and 403 responses include a sanitized `WWW-Authenticate`
challenge. Unlisted routes are denied by security before MVC routing. Framework
routing errors and unexpected infrastructure failures are not exhaustively
covered by this error contract.

For the four [bounded JSON POSTs](#json-request-body-limits), the filter
returns `application/json` with `Cache-Control: no-store` and these exact
public messages. It adds no `Retry-After`, `WWW-Authenticate` or `Location`.

**HTTP 413**

```json
{
  "code": "REQUEST_TOO_LARGE",
  "message": "The request body exceeds the allowed size."
}
```

**HTTP 415**

```json
{
  "code": "UNSUPPORTED_REQUEST_MEDIA_TYPE",
  "message": "Unsupported request media type or encoding."
}
```

Missing or malformed media parameters may reach MVC. Framework, container
and proxy responses can differ. An interrupted upload can close without
a JSON response. Job routes retain their own `413 JOB_REQUEST_TOO_LARGE`
and `415 JOB_UNSUPPORTED_MEDIA_TYPE` contracts.

A password delegate exception is not automatically an `AUTH_OPERATION_FAILED`
response. The [Job API](docs/ASYNC_JOBS.md#101-http-error-responses)
uses separate budgets. Job rate and owner quota rejections return 429.
Only rate rejections include `Retry-After`. Registry, executor or shutdown
rejections use `503 JOB_SERVICE_UNAVAILABLE`.

### Build Artifacts

| Artifact | Purpose |
|---|---|
| `cryptoflow-0.1.0-SNAPSHOT.jar` | Standard Java JAR |
| `cryptoflow-0.1.0-SNAPSHOT-app.jar` | Executable Spring Boot application (regular build) |
| `cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar` | Executable JMH runner (`benchmark` profile) |

Stop the running application with Ctrl+C before rebuilding, especially
on Windows, where open JAR files may prevent Maven from cleaning
`target/`. A clean benchmark build removes the previous application JAR
and skips Spring Boot repackaging. Run a regular clean build again
when you want to launch the application.

The original `Main` smoke-test entry point remains available in the
standard JAR:

```bash
java -cp target/cryptoflow-0.1.0-SNAPSHOT.jar io.github.bagpiper1458.cryptoflow.Main
```

Expected output: `Hello, CryptoFlow!`

### Run Performance Benchmarks

The regular build does not enable the benchmark profile.
Use a clean profile build to compile and package the JMH benchmarks.
Keep Docker Engine running during the profile build for Testcontainers tests.
This profile disables JaCoCo via `jacoco.skip=true`. A clean profile build
removes previous coverage reports and does not generate new ones; use a
regular clean verify to restore them. The archived performance results
predate Spring Boot integration;
they are not new backend performance measurements.

#### Windows (PowerShell)

```powershell
.\mvnw.cmd -Pbenchmark clean verify
```

#### Linux / macOS

```bash
./mvnw -Pbenchmark clean verify
```

#### List Available Benchmarks

```bash
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar -l
```

#### Run a Smoke Benchmark

```bash
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*MatrixMultiplicationBenchmark.evaluation" -p size=4,64 -wi 1 -i 1 -w 1s -r 1s -f 1 -t 1 -prof gc -foe true
```

For post-integration regression checks, the full set of benchmark methods
can also be exercised with short runs:

```bash
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*MatrixMultiplicationBenchmark.*" -p size=4 -wi 1 -i 1 -w 1s -r 1s -f 1 -t 1 -prof gc -foe true
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*Aes128Benchmark.*" -wi 1 -i 1 -w 1s -r 1s -f 1 -t 1 -prof gc -foe true
```

Smoke measurements validate the benchmark execution path and should not be
used as final performance results.

#### Reproduce Full Benchmarks

Create a separate output directory to preserve the published results.

Windows (PowerShell):

```powershell
New-Item -ItemType Directory -Force -Path "benchmarks/reproduction"
```

Linux / macOS:

```bash
mkdir -p benchmarks/reproduction
```

Run the matrix and AES benchmarks from the repository root:

```bash
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*MatrixMultiplicationBenchmark.*" -wi 3 -i 5 -w 1s -r 1s -f 2 -t 1 -prof gc -foe true -rf json -rff benchmarks/reproduction/matrix-results.json

java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*Aes128Benchmark.*" -wi 3 -i 5 -w 1s -r 1s -f 2 -t 1 -prof gc -foe true -rf json -rff benchmarks/reproduction/aes-results.json
```

See the [Benchmark Report](benchmarks/BENCHMARKS.md) for the
reference environment, detailed methodology, and results.

## Related Research

CryptoFlow builds upon research on efficient structured
matrix-vector multiplication over GF(2^8).

- [Dynamic Matrix Multiplication](https://github.com/bagpiper1458/dynamic-matrix-multiplication)

The original research implementation is written in C++.
CryptoFlow integrates a Java implementation into an extensible
software architecture for cryptographic experiments,
automated verification, and performance benchmarking.

## Security Notice

CryptoFlow contains two independent cryptographic
implementations with different purposes.

### Experimental AES-128

The custom AES-128 implementation and Dynamic Multiplication
algorithm are intended for research, education, and
performance benchmarking only.

They have not undergone a comprehensive security audit
or side-channel resistance evaluation and must not be used
to protect sensitive information.

### JCA AES-GCM

Authenticated encryption is implemented using the Java
Cryptography Architecture and AES/GCM/NoPadding.

The current implementation does not provide a complete
production-ready security system. The local REST API receives raw
caller-supplied keys, plaintext, and AAD as Base64 strings. These are
sensitive values, not protected merely by Base64 encoding or redacted
DTO `toString()` methods. Do not log request or response bodies, and
do not expose the current service to untrusted networks. Interactive
API documentation is also intended for local development only; review
its access controls before any deployment.

The browser UI likewise sends cryptographic inputs to the server. It does not
persist keys or cryptographic inputs/results in local or session storage.
Page cleanup is not secure erasure; copied values, DevTools and browser
extensions may retain sensitive data. Client-side abort and duplicate-submit
protection do not provide server-side rollback or idempotency.

The database persistence path stores user account data (including password
hashes) and user-owned operation metadata, not cryptographic inputs or outputs. This metadata is not a complete audit
trail and may still reveal usage patterns. The Compose database credentials
and JWT signing secret are local development secrets stored in a Git-ignored
`.env` file, not a
production secret-management solution. Docker port binding is loopback-only;
production database access, least-privilege grants, backups, and retention
policies require separate design.

Production deployment requires additional safeguards,
including:

- Secure key generation, storage, and rotation.
- Per-key encryption limits.
- Nonce lifecycle and collision risk management.
- Deployment-level request and connection controls beyond the existing
  [JSON body limits](#json-request-body-limits), [Job limits](docs/ASYNC_JOBS.md#8-resource-limits-and-backpressure)
  and [password concurrency limits](docs/CONCURRENCY.md#step-64-password-work-admission).
  Per-request body checks do not cap network traffic, HTTP framing or
  peak heap allocation. Slow clients and aggregate demand still require
  [separate safeguards](docs/CONCURRENCY.md#resource-and-transport-limitations).
- Secure transport (TLS), production secret storage and signing-key rotation.
- Login rate limiting, account lifecycle, password policy review and token revocation strategy.
- Deployment-specific authorization review, Swagger access restrictions, and CORS policy.
- Robust authentication infrastructure failure handling and security logging.
- Review of request, exception, and infrastructure logging for data leakage.
- Security auditing and operational monitoring.

Do not use this project to protect sensitive information
until the necessary security controls have been implemented
and reviewed.
