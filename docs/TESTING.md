# CryptoFlow — Testing and Verification

This guide records local verification through Step 6.5 and preserves earlier
snapshots from Step 6.4 through Phase 5. See the [project README](../README.md),
[frontend README](../frontend/README.md), [concurrency guide](CONCURRENCY.md)
and [asynchronous job guide](ASYNC_JOBS.md).

## 1. Final regression summary

### Phase 6.5 local verification

**2026-12-29 (UTC+08:00).** Step 6.5.6 passed **1,186 distinct automated
tests** and all [six coverage gates](#3-coverage-and-quality-gates).
The [Step 6.4 baseline](#phase-64-local-verification) had 1,097 cases.
AC-01 through AC-43 passed within their verified scope. AC-44 remains
pending documentation, pull request review and GitHub Actions verification.

| Layer | Scope | Passed | Failures / errors / skips | Added since Step 6.4 |
|---|---|---:|---:|---:|
| Standard backend | 68 executable classes | 769 | 0 / 0 / 0 | 84 |
| Vitest | 17 files | 330 | 0 / 0 / 0 | 5 |
| Playwright | 8 Chromium specs | 87 | 0 / 0 / 0 | 0 |
| **Distinct cases** | **All three layers** | **1,186** | **0 / 0 / 0** | **89** |

| Step 6.5.6 run | Passed executions |
|---|---:|
| [Request-size selector](#request-size-and-workload-suites) | 113 |
| [Authentication resource selector](#resource-management-suites) | 26 |
| [Asynchronous Job selector](#asynchronous-job-suites) | 352 |
| Benchmark-profile backend | 769 |
| Standard backend | 769 |
| Vitest | 330 |
| Playwright | 87 |
| **Total executions** | **2,446** |

The three focused runs made 491 executions. The request-size and Job
selectors both include all 22 OpenAPI cases, leaving **469 distinct
focused backend cases**. Both full Maven profiles ran the same 769 test
identities, including all 469. The five Maven invocations account for
2,029 executions. No test retries or flaky records were reported. JMH
discovery and smoke configurations do not count toward either test total.

The locked npm install reported zero vulnerabilities. TypeScript compilation
and the [Vite production build](../frontend/README.md#step-65-local-bundle-observations)
passed with all eight page chunks. ESLint reported zero errors and zero
warnings. The [isolated browser run](#isolated-browser-e2e) and cleanup
also passed. These results describe local verification only.

### Phase 6.4 local verification

**2026-12-28 (UTC+08:00).** Step 6.4.6 passed all 36 resource management
acceptance criteria within the [verified scope](#7-verification-limits-and-future-work).
All six [coverage gates](#3-coverage-and-quality-gates) passed locally.
GitHub Actions and post-merge verification require separate evidence.

| Layer | Scope | Passed | Failures / errors / skips | Added since Step 6.3 |
|---|---|---:|---|---:|
| Standard backend | 65 executable classes | 685 | 0 / 0 / 0 | 27 |
| Vitest | 17 files | 325 | 0 / 0 / 0 | 2 |
| Playwright | 8 Chromium specs | 87 | 0 / 0 / 0 | 0 |
| **Distinct cases** | **All three layers** | **1,097** | **0 / 0 / 0** | **29** |

The [Step 6.3 baseline](#phase-63-local-verification) contained 1,068 cases.
Five new backend classes added 26 cases. One additional OpenAPI case
covers both public authentication operations. Two new MSW cases exercise
[registration and login recovery](../frontend/README.md#authentication-capacity-recovery).

| Step 6.4.6 run | Passed executions |
|---|---:|
| [Resource selector](#resource-management-suites) | 26 |
| [Asynchronous selector](#asynchronous-job-suites) | 347 |
| Benchmark-profile backend | 685 |
| Standard backend | 685 |
| Vitest | 325 |
| Playwright | 87 |
| **Total executions** | **2,155** |

The two full Maven builds ran identical sets of 685 test identities.
They include all 373 cases from the two focused runs. Each invocation
passed without Surefire retries or flaky records. JMH discovery and
smoke configurations contribute no automated test cases.

`npm ci` succeeded with zero vulnerabilities reported in that audit.
TypeScript compilation and the Vite production build passed. All eight
lazy pages remained split, including the [JobsPage chunk](../frontend/README.md#step-64-local-bundle-observations).
ESLint reported zero errors and zero warnings.

### Phase 6.3 local verification

**2026-12-27 (UTC+08:00).** Step 6.3.7 completed the following runs locally.
All six [coverage gates](#3-coverage-and-quality-gates), the production
frontend build and ESLint passed. PR checks require separate evidence.

| Layer | Scope | Passed | Failures / errors / skips | Added since Step 6.2 |
|---|---|---:|---|---:|
| Standard backend | 60 test classes | 658 | 0 / 0 / 0 | 94 |
| Vitest | 17 test files | 323 | 0 / 0 / 0 | 131 |
| Playwright | 8 Chromium specs | 87 | 0 / 0 / 0 | 12 |
| **Distinct cases** | **All three layers** | **1,068** | **0 / 0 / 0** | **237** |

Backend additions cover listing (63) and cancellation (31), including
extensions to existing suites. Vitest added clients and hooks (84) and
dashboard integration (47). Playwright added jobs (3), route protection
(5) and responsive checks (4).

The [asynchronous regression](#asynchronous-job-suites) passed 346/346
across 27 classes. Three separate focused invocations each passed 18/18
cancellation cases. All 54 executions repeat cases in that 346. The
standard build includes all 346 and the original 73 concurrency cases.
The [benchmark profile](#jmh-compatibility) ran the same 658 backend tests.
Discovery and smoke configurations add no automated test cases.

### Phase 6.2 local verification

**2026-12-25 (UTC+08:00).** Step 6.2.7 completed the following checks locally.
GitHub Actions runs separately. These observations do not establish a CI,
pull request or merge outcome.

| Test layer | Scope | Passed | Failures / errors / skips |
|---|---|---:|---|
| Standard backend | 52 Surefire suites | 564 | 0 / 0 / 0 |
| Frontend | 8 Vitest files | 192 | 0 / 0 / 0 |
| Chromium E2E | 7 Playwright spec files | 75 | 0 / 0 / 0 |
| **Distinct automated test cases** | **All three layers** | **831** | **0 / 0 / 0** |

Both Maven builds passed without Surefire retries. Playwright recorded no
retries or flaky cases. The production frontend build retained route-based
code splitting and ESLint passed. All six [coverage gates](#3-coverage-and-quality-gates)
passed. The benchmark profile ran the same 564 cases before the standard
build. Its repeated tests and the 12 JMH smoke configurations add no cases.

| Backend inventory | Added | Running total |
|---|---:|---:|
| Phase 5 baseline | 251 | 251 |
| Step 6.1 concurrency, all preserved | 73 | 324 |
| Step 6.2.3 executor | 41 | 365 |
| Step 6.2.4 processing | 53 | 418 |
| Step 6.2.5 API and security, including two new OpenAPI cases | 132 | 550 |
| Step 6.2.6 concurrency and resource protection | 14 | 564 |

At Step 6.2 the [19 job-related classes](#asynchronous-job-suites) covered
**252 cases**. They included all 14 cases then in `OpenApiDocumentationTest`,
of which 12 already belonged to the 324-case baseline. The net increase
was **240 backend cases**.

### Phase 6.1 local verification

**2026-12-25 (UTC+08:00).** Step 6.1.7 ran the backend twice, once under
the benchmark profile and once under the standard profile. The final
standard build produced 34 Surefire XML reports with 324 test cases,
zero failures, zero errors and zero skips. The 73 concurrency cases are
included in the 324. Repeated executions do not increase the inventory.

| Local check | Expected | Observed |
|---|---:|---|
| Step 6.1.6.4 combined concurrency run | 73 | 73 passed in one Maven execution (35.842 s) |
| Step 6.1.7 benchmark profile | 324 | 324 passed, build successful (59.770 s) |
| JMH discovery | 5 methods | 3 matrix and 2 AES methods listed |
| JMH compatibility smoke runs | 12 configurations | 6 matrix and 6 AES completed |
| Step 6.1.7 standard backend regression | 324 | 324 passed, build successful (1 min 4 s) |
| JaCoCo report and check | Both gates enforced | Both passed, 56 classes analyzed |

The **591-test project inventory** comprises 324 backend, 192 Vitest and
75 Playwright tests. The frontend and E2E counts come from the previous
Phase 5 verification. Step 6.1.7 did not rerun those suites. This is a
local record and makes no claim about Phase 6.1 PR checks or merge status.

### Phase 5 historical regression

Verification date: **2026-12-19 (UTC+08:00)**. The results below summarize
developer-provided local output and reported acceptance checks, not an
independent rerun of the repository by the documentation author.

| Suite | Framework | Tests | Result |
|---|---|---:|---|
| Backend unit and integration | JUnit, Spring Boot, MockMvc, Mockito, Testcontainers | 251 | PASS (0 failures, 0 errors, 0 skipped) |
| Frontend utility unit | Vitest | 85 | PASS |
| Frontend component integration | React Testing Library, Vitest, jsdom, MSW | 107 | PASS |
| Browser end-to-end | Playwright, Chromium, real backend and MariaDB | 75 | PASS (developer-reported) |
| **Total** | Three independently executed suites | **518** | **PASS** |

The backend Maven `clean verify` completed in 39.186 s; JaCoCo reported
that all configured coverage checks were met. Vitest completed 192 tests
in eight files in 4.17 s. TypeScript/Vite production build and ESLint
completed successfully. The E2E completion was reported without a final
console transcript or duration. These counts describe test cases, not
unique requirements; lower-level and browser suites intentionally overlap.

The documentation-stage verification baseline is PR #54 (`6a75919`),
the merged quality-gate implementation. Final CI for the documentation
PR and its post-merge verification remain release-stage checks.

## 2. Test architecture

| Level | Scope | Dependencies |
|---|---|---|
| Backend unit | Arithmetic, matrix implementation, AES, input validation, error handling | Java/JUnit, test doubles where appropriate |
| Backend integration | REST contracts, JWT, persistence, ownership, security and migration | Spring Boot, MockMvc, MariaDB Testcontainers, Flyway |
| JSON request boundaries | Bounded reads, security order, body and decoded limits, side effects and recovery | Instrumented streams, MockMvc, HTTP/1.1 loopback, embedded Tomcat and isolated MariaDB |
| Authentication resources | Shared BCrypt admission, rejection, permit recovery, transaction and pool boundaries | Controlled delegates, Spring contexts, MockMvc, embedded Tomcat and isolated MariaDB |
| Job unit and service | Admission, snapshot consistency, cancellation races, deadlines, quota recovery and shutdown | Java 21, Spring context, controlled clocks and worker gates |
| Job HTTP transport | Chunked submission at 4,096 and 4,097 bytes, empty-body checks for listing and cancellation, multi-user saturation and recovery | HTTP client, embedded Tomcat, signed JWTs and MariaDB Testcontainers |
| Frontend utility | Encoding, input validation, formatting | Vitest, Node environment and controlled browser API doubles |
| Frontend component integration | Forms, auth state, API interactions, dashboard, history, Jobs workspace and polling | React Testing Library, jsdom, MSW HTTP mocks |
| Browser E2E | Actual UI, client navigation, authenticated HTTP, persisted metadata and isolation | Chromium, Vite E2E proxy, Spring Boot, isolated MariaDB |

The experimental Dynamic Multiplication and AES implementations are tested
for correctness and benchmark compatibility. The web application's
authenticated encryption uses JCA AES-128-GCM; experimental benchmark
results do not establish improvements in application-level latency.

### Backend verification
The 68 classes count concrete Surefire suites. The abstract
`MatrixMultiplierContractTest` supplies shared tests to
`NaiveMatrixMultiplierTest` and `DynamicMatrixMultiplierTest`.


Step 6.3 extends the Step 6.2 tests for bounded workers, owner visibility,
input validation, rate limits and recovery with owner-scoped pagination
and queued cancellation. MockMvc exercises the
security chain in process. A separate embedded-server test checks the
actual chunked body boundary. The [job test guide](ASYNC_JOBS.md#13-testing-and-reproducibility)
explains what these tests establish.

Phase 6.1 adds [73 concurrency cases](CONCURRENCY.md#2-verification-scope)
to the original 251 JUnit tests. The Phase 5 suite included the following checks.

- GF(2^8) arithmetic, including 65,536 exhaustive multiplication comparisons.
- Naive and dynamic matrix multiplication, Toeplitz/circulant contracts and
  960 randomized differential comparisons with fixed seeds.
- AES state, key schedule, MixColumns, known-answer vectors and 512
  encryption/decryption comparisons against JCA.
- AES-GCM round trips, wrong key/AAD, nonce/ciphertext/tag tampering,
  binary data, boundary sizes and invalid input rejection.
- Status and crypto API contracts, OpenAPI metadata, controller/service
  interactions and error mapping.
- Flyway schema validation, repository constraints, rollback, operation
  persistence, registration/login, BCrypt and JWT authentication.
- Protected endpoints, operation ownership, per-user statistics, pagination
  and cross-user data isolation.

The JUnit cases above contain the exhaustive and differential comparisons.
The totals count each test case once.

### Request size and workload verification

| Test class | Cases | Added since Step 6.4 | Evidence |
|---|---:|---:|---|
| `JsonRequestSizeFilterTest` | 58 | 58 | Route matching, no stream access on declared overflow, fragmented reads, probe bounds, cursor isolation and failures |
| `JsonRequestBoundaryIntegrationTest` | 9 | 9 | MockMvc, password saturation, service entry, maximum AES-GCM round trip, UTF-16 binding and persistence |
| `JsonRequestHttpIntegrationTest` | 8 | 8 | Embedded Tomcat, real fixed and chunked requests, error precedence, interrupted uploads, concurrency, recovery and Job accounting |
| `CryptoInputDecoderTest` | 16 | 4 | Padded and unpadded Base64, multibyte data and decoded limits within identical encoded lengths |
| `OpenApiDocumentationTest` | 22 | 5 | Generated API inventory, 413/415 schemas and headers, filter order, authentication and MVC compatibility |
| **Request-size selector** | **113** | **84** | **Five classes** |

The [HTTP tests](../src/test/java/io/github/bagpiper1458/cryptoflow/controller/JsonRequestHttpIntegrationTest.java)
observed fixed `Content-Length` and chunked transfer without a declared
length on all four POSTs. Legal trailing whitespace brought valid bodies to
4,096 or 393,216 bytes and one byte over. Exact-limit operations succeeded.
Oversized malformed JSON returned 413 before parsing, while short malformed
JSON returned 400. Tests also checked 401 before size enforcement and
explicit 415 rejection before overflow. Each route recovered after a
controlled incomplete fixed-length upload.

The filter unit tests measure application bytes consumed. An understated
length on a controlled stream says nothing about which HTTP frames Tomcat
accepts. MockMvc separately established that an oversized login skips both
real and dummy password checks and issues no JWT. Rejected registrations
created no users. Oversized Crypto calls skipped the service and cipher.
Invalid decoded inputs and failed decryption authentication added no
metadata. See [request processing](CONCURRENCY.md#bounded-json-request-processing)
for the different rejection points.

### Resource management verification

| New test class | Cases | Evidence |
|---|---:|---|
| `AuthenticationResourceConfigurationTest` | 11 | Default, bounds, invalid settings, singleton wiring and BCrypt cost |
| `PasswordWorkLimiterTest` | 7 | Synchronous execution, contention, rejection, recovery, exceptions and interruption |
| `AuthenticationResourceIntegrationTest` | 2 | Real HTTP 503 body and headers, no user creation or JWT on rejection, and delegate failure recovery |
| `DatabaseResourceLifecycleIntegrationTest` | 4 | MockMvc, thread-bound resources, write ordering and isolated pool recovery |
| `ResourceIsolationConcurrencyTest` | 2 | Mixed HTTP workloads during saturation and a separate context-close test |
| **Resource selector** | **26** | **Five classes** |

With two occupied password slots, the HTTP tests observed the same 503
for registration and both known and unknown login names. Duplicate
registration still returned 409. After recovery, unknown names and wrong
passwords again returned 401. A separate controlled delegate failure
returned HTTP 500 without exposing internal details. A subsequent login
succeeded while the other slot was still occupied.

The Step 6.4 `OpenApiDocumentationTest` addition verifies the 503 response
on both public authentication operations. It now runs in both the request-size
and asynchronous selectors, outside the five resource classes.
The [lifecycle guide](CONCURRENCY.md#step-64-password-work-admission)
distinguishes direct observations from limits on what these schedules prove.

### Frontend utility and integration verification

| Test scope | Tests |
|---|---:|
| `encoding.test.ts` | 31 |
| `cryptoValidation.test.ts` | 34 |
| `formatters.test.ts` | 20 |
| `BackendStatus.test.tsx` | 8 |
| `AuthIntegration.test.tsx` | 31 |
| `CryptoForm.test.tsx` | 33 |
| `DashboardPage.test.tsx` | 16 |
| `HistoryPage.test.tsx` | 26 |
| `jobApi.test.ts`, `jobErrors.test.ts`, `useJobs.test.tsx`, `useJobActions.test.tsx`, `useJobPolling.test.tsx` | 84 |
| `JobsPage.test.tsx`, `MatrixJobForm.test.tsx`, `JobList.test.tsx`, `JobDetails.test.tsx` | 47 |
| **Total (17 files)** | **330** |

Utilities cover strict Base64 and UTF-8 conversion, Unicode rejection,
AES key and payload validation, AAD/size boundaries and formatting.
Component suites exercise loading, success, errors, retry, form
validation, authenticated requests, session lifecycle, statistics,
pagination, refresh and cancellation-related behavior. MSW isolates
HTTP responses; these tests do not require a live application database.
Step 6.5 retained the two parameterized 503 interactions and added
[two Auth and three Crypto 413 cases](../frontend/README.md#step-65-request-size-compatibility-tests).
The historical comparison uses counts and scenario coverage where complete
prior individual test IDs were unavailable.

### Browser end-to-end verification

| Spec | Tests | Main coverage |
|---|---:|---|
| `smoke.spec.ts` | 2 | Real backend status, homepage connectivity |
| `public-routes.spec.ts` | 22 | Navigation, static benchmark dashboard, not-found and protected routes |
| `authentication.spec.ts` | 14 | Registration, login, profile, duplicate/invalid credentials, SPA redirects, logout, reload and storage |
| `crypto.spec.ts` | 16 | Key generation, Unicode round trips, distinct nonce samples, validation, authentication failures, cleanup |
| `dashboard-history.spec.ts` | 12 | Empty/populated views, distribution, latest operations, pagination, refresh |
| `user-isolation.spec.ts` | 6 | Separate users/contexts, operation ownership and metadata isolation |
| `jobs.spec.ts` | 3 | Real submissions, results, status filters, page boundaries, selection, refresh and owner isolation |
| `responsive.spec.ts` | 12 | Navigation, layouts and overflow, including Jobs at 1440 × 900, 768 × 1024, 390 × 844 and 320 × 720 |
| **Total (8 specs)** | **87** | |

These tests use the real API and database rather than MSW. Authentication
credentials are intentionally held in memory and the suite verifies that
reloading clears the session and browser storage does not persist them.
Synthetic accounts and operations are used only in the dedicated E2E stack.
Step 6.5 added no Playwright 413 cases. The backend HTTP suite verified
the server responses and MSW exercised the UI recovery paths.

## 3. Coverage and quality gates

### Phase 6.5 JaCoCo results

The standard build ran JaCoCo `prepare-agent`, `report` and `check`.
Both gates passed. The table uses report-level counters from
`target/site/jacoco/jacoco.xml`. Changes are percentage points against
[Step 6.4](#phase-64-jacoco-results).

| Metric | Covered | Missed | Total | Coverage | Minimum | Change (pp) |
|---|---:|---:|---:|---:|---:|---:|
| Instructions | 7,694 | 196 | 7,890 | 97.52% | — | +0.07 |
| Branches | 622 | 55 | 677 | 91.88% | 80% | +0.38 |
| Lines | 1,710 | 66 | 1,776 | 96.28% | 90% | +0.05 |
| Complexity | 651 | 65 | 716 | 90.92% | — | +0.35 |
| Methods | 362 | 11 | 373 | 97.05% | — | +0.13 |
| Classes | 115 | 0 | 115 | 100.00% | — | 0.00 |

### Step 6.5 Vitest V8 results

All four global thresholds passed. The report matched [Step 6.4](#step-64-vitest-v8-results)
on all four metrics. On the frontend, Step 6.5 changed only tests.

| Metric | Covered | Missed | Total | Coverage | Minimum | Change (pp) |
|---|---:|---:|---:|---:|---:|---:|
| Statements | 811 | 108 | 919 | 88.24% | 70% | 0.00 |
| Branches | 593 | 92 | 685 | 86.56% | 70% | 0.00 |
| Functions | 227 | 52 | 279 | 81.36% | 60% | 0.00 |
| Lines | 763 | 102 | 865 | 88.20% | 70% | 0.00 |

### Phase 6.4 JaCoCo results

The standard build ran `prepare-agent`, `report` and `check`. It generated
nonempty `target/jacoco.exec`, `target/site/jacoco/index.html` and
`target/site/jacoco/jacoco.xml`. The table uses the report-level XML counters
from the 685-test run. Both configured gates passed.

| Metric | Covered | Missed | Total | Coverage | Minimum | Change from Step 6.3 (pp) |
|---|---:|---:|---:|---:|---:|---:|
| Instructions | 7,371 | 193 | 7,564 | 97.45% | — | +0.17 |
| Branches | 581 | 54 | 635 | 91.50% | 80% | +0.24 |
| Lines | 1,634 | 64 | 1,698 | 96.23% | 90% | +0.16 |
| Complexity | 615 | 64 | 679 | 90.57% | — | +0.48 |
| Methods | 346 | 11 | 357 | 96.92% | — | +0.38 |
| Classes | 112 | 0 | 112 | 100.00% | — | 0.00 |

### Step 6.4 Vitest V8 results

All four global gates passed. The V8 report displayed the same percentages
as [Step 6.3](#step-63-vitest-v8-results). Step 6.4 changed only tests
on the frontend.

| Metric | Covered | Total | Coverage | Minimum |
|---|---:|---:|---:|---:|
| Statements | 811 | 919 | 88.24% | 70% |
| Branches | 593 | 685 | 86.56% | 70% |
| Functions | 227 | 279 | 81.36% | 60% |
| Lines | 763 | 865 | 88.20% | 70% |

### Phase 6.3 JaCoCo results

The final standard build supplied these report-level counters from
`target/site/jacoco/jacoco.xml`. Both configured gates passed.

| Metric | Covered | Missed | Total | Coverage | Minimum | Change from Step 6.2 (pp) |
|---|---:|---:|---:|---:|---:|---:|
| Instructions | 7,270 | 203 | 7,473 | 97.28% | — | +0.14 |
| Branches | 574 | 55 | 629 | 91.26% | 80% | +0.04 |
| Lines | 1,615 | 66 | 1,681 | 96.07% | 90% | +0.08 |
| Complexity | 600 | 66 | 666 | 90.09% | — | −0.40 |
| Methods | 335 | 12 | 347 | 96.54% | — | +0.40 |
| Classes | 109 | 0 | 109 | 100.00% | — | 0.00 |

Complexity coverage fell from 90.49% to 90.09%. JaCoCo enforces only
the line and branch thresholds shown above.

### Step 6.3 Vitest V8 results

The global frontend report in `frontend/coverage/index.html` displayed
these percentages. All four gates passed.

| Metric | Covered | Total | Coverage | Minimum |
|---|---:|---:|---:|---:|
| Statements | 811 | 919 | 88.24% | 70% |
| Branches | 593 | 685 | 86.56% | 70% |
| Functions | 227 | 279 | 81.36% | 60% |
| Lines | 763 | 865 | 88.20% | 70% |

### Phase 6.2 JaCoCo results

The 2026-12-25 standard `clean verify` generated the following report-level
counters in `target/site/jacoco/jacoco.xml`. Deltas are percentage points
from the [Phase 6.1 baseline](#phase-61-jacoco-results).

| Metric | Covered | Missed | Total | Coverage | Change (pp) | Minimum |
|---|---:|---:|---:|---:|---:|---:|
| Instructions | 6,103 | 180 | 6,283 | 97.14% | +0.94 | — |
| Branches | 426 | 41 | 467 | 91.22% | +7.22 | 80% |
| Lines | 1,413 | 59 | 1,472 | 95.99% | +0.56 | 90% |
| Complexity | 495 | 52 | 547 | 90.49% | +5.58 | — |
| Methods | 299 | 12 | 311 | 96.14% | +2.63 | — |
| Classes | 98 | 0 | 98 | 100.00% | 0.00 | — |

Both JaCoCo gates passed. The Step 6.2.7 Vitest run reproduced all four
V8 metrics in the frontend coverage table below and passed each existing gate.

### Phase 6.1 JaCoCo results

The final standard build used JaCoCo 0.8.16. Percentages use the root
counters in `target/site/jacoco/jacoco.xml`, rounded to two decimals.
Changes are percentage points relative to the Phase 5 figures below.

| Metric | Covered | Missed | Total | Coverage | Change (pp) | Minimum |
|---|---:|---:|---:|---:|---:|---:|
| Instructions | 2,988 | 118 | 3,106 | 96.20% | +0.32 | — |
| Branches | 168 | 32 | 200 | 84.00% | +0.50 | 80% |
| Lines | 772 | 37 | 809 | 95.43% | +0.37 | 90% |
| Complexity | 242 | 43 | 285 | 84.91% | 0.00 | — |
| Methods | 173 | 12 | 185 | 93.51% | 0.00 | — |
| Classes | 56 | 0 | 56 | 100.00% | 0.00 | — |

Maven ran both `jacoco:report` and `jacoco:check` during `verify`.
The bundle gates remain at least 90% line and 80% branch coverage.
The execution data, HTML index and XML report were all nonempty.

### Backend (JaCoCo 0.8.16)

The following table preserves the Phase 5 baseline from 2026-12-19.

| Metric | Covered | Total | Coverage | Minimum |
|---|---:|---:|---:|---:|
| Instructions | 2,978 | 3,106 | 95.88% | — |
| Branches | 167 | 200 | 83.50% | 80% |
| Lines | 769 | 809 | 95.06% | 90% |
| Complexity | 242 | 285 | 84.91% | — |
| Methods | 173 | 185 | 93.51% | — |
| Classes | 56 | 56 | 100.00% | — |

The bundle-level line and branch gates pass during Maven's `verify`
phase. AES, matrix, GCM and core crypto packages show 100% instruction
and branch coverage in the report. This does not imply formal
cryptographic verification.

### Frontend (Vitest 5.1.2 / V8)

The table and per-directory observations here record the earlier Phase 5
scope, reproduced globally in Step 6.2. See [current V8 results](#step-65-vitest-v8-results).

| Metric | Covered | Total | Coverage | Minimum |
|---|---:|---:|---:|---:|
| Statements | 428 | 568 | 75.35% | 70% |
| Branches | 291 | 378 | 76.98% | 70% |
| Functions | 115 | 183 | 62.84% | 60% |
| Lines | 420 | 556 | 75.53% | 70% |

All four global thresholds pass. Tests, test support, generated benchmark
data and type-only source directories are excluded according to
`frontend/vitest.config.ts`. Thresholds are not automatically updated or
applied per file. Utility modules and dashboard components each report
100% for all four metrics. API statements reach 96.42%, crypto component
statements 96.66%, history component statements 96.29%, auth context
statements 97.36%, and hook statements 96.66%.

Some entry points, layouts, route wrappers, benchmark components and
public pages have little or no measured Vitest coverage. Browser tests
exercise public navigation and benchmark rendering, but their coverage
is not collected into the V8 report. JaCoCo and V8 percentages must not
be combined into one application coverage number.

## 4. Local reproduction (Windows PowerShell)

Prerequisites: JDK 21, Docker Engine and Compose, Node.js 26.15.0
(the CI version), npm and the included Maven Wrapper. Execute each
block from the indicated working directory; stop on any nonzero exit
code and resolve the failure before proceeding.

### Backend

From the repository root, with Docker running and no JVM using files
under `target/`:

```powershell
docker version
.\mvnw.cmd clean verify
```

Expect 769 passing tests in 68 executable classes, a JaCoCo coverage report, all coverage checks
met, `BUILD SUCCESS`. A plain `.\mvnw.cmd test` runs tests but is not
the complete verification gate.

```powershell
Invoke-Item target/site/jacoco/index.html
```

### Focused and combined concurrency runs

Use Java 21 and the Maven Wrapper from the repository root. Docker Engine
is required for the five Spring Boot suites. They start MariaDB 11.4 with
Flyway in `cryptoflow_test`. The three cryptographic core classes run
without Spring or Docker. See the [worker and timeout settings](CONCURRENCY.md#13-test-execution-and-reproducibility).

Run an individual class to isolate a failure. The expected counts follow
the [suite inventory](CONCURRENCY.md#2-verification-scope).

```powershell
.\mvnw.cmd "-Dtest=UserRegistrationConcurrencyIntegrationTest" test
.\mvnw.cmd "-Dtest=AesGcmCipherConcurrencyTest" test
.\mvnw.cmd "-Dtest=ExperimentalAes128ConcurrencyTest" test
.\mvnw.cmd "-Dtest=MatrixMultiplierConcurrencyTest" test
.\mvnw.cmd "-Dtest=CryptoConcurrencyIntegrationTest" test
.\mvnw.cmd "-Dtest=AuthenticationConcurrencyIntegrationTest" test
.\mvnw.cmd "-Dtest=UserQueryConcurrencyIntegrationTest" test
.\mvnw.cmd "-Dtest=TransactionRollbackConcurrencyIntegrationTest" test
```

Run all eight together to check for interference in one Maven execution.
The expected total is 73 with zero failures, errors or skips.

```powershell
.\mvnw.cmd "-Dtest=UserRegistrationConcurrencyIntegrationTest,AesGcmCipherConcurrencyTest,ExperimentalAes128ConcurrencyTest,MatrixMultiplierConcurrencyTest,CryptoConcurrencyIntegrationTest,AuthenticationConcurrencyIntegrationTest,UserQueryConcurrencyIntegrationTest,TransactionRollbackConcurrencyIntegrationTest" test
```

Inspect `target/surefire-reports/TEST-*.xml` before the next clean build.
The registration race can produce duplicate-key diagnostics. The rollback
suite expects a controlled persistence error and checks the exact exception
and transaction outcome. Investigate any unexpected error, timeout,
skipped case or mismatch in the [combined results](CONCURRENCY.md#12-combined-regression-results).

### Request size and workload suites

From the repository root with Java 21 and Docker, run the five classes
against isolated Testcontainers infrastructure.

```powershell
.\mvnw.cmd "-Dtest=JsonRequestSizeFilterTest,JsonRequestBoundaryIntegrationTest,JsonRequestHttpIntegrationTest,CryptoInputDecoderTest,OpenApiDocumentationTest" test
```

Expect [113 cases](#request-size-and-workload-verification). For each
selector, inspect only fresh Surefire XML for its classes. Compare class
and test names including parameter indices before a later clean build
replaces the reports. Check for failures, errors, skips and retry records.

### Resource management suites

Run from the repository root with JDK 21 and Docker. The integration
tests use MariaDB Testcontainers and verify the `cryptoflow_test` database.
Leave the small connection pool and controlled password delegates in
the test contexts.

```powershell
.\mvnw.cmd "-Dtest=AuthenticationResourceConfigurationTest,PasswordWorkLimiterTest,AuthenticationResourceIntegrationTest,DatabaseResourceLifecycleIntegrationTest,ResourceIsolationConcurrencyTest" test
```

Expect [26 cases in five classes](#resource-management-verification).
Check fresh Surefire XML for these classes before running the next command.
Count each class and test name, including parameter indices, once per run.
Ignore stale reports and check for failures, errors, skips and reruns.

### Asynchronous job suites

Run from the repository root with Java 21 and Docker available. At Step
6.2 the first three groups had 94, 144 and 14 tests (252 in 19 classes).
Step 6.3 recorded 99 + 155 + 18 = 272 cases in those classes and 346
across all 27. Step 6.4 added one authentication OpenAPI case, reaching
99 + 156 + 18 = 273 in 19 classes and 347 in 27. Step 6.5 added five
more OpenAPI cases (17 to 22). The current first 19 classes contain
99 + 161 + 18 = 278 cases. Adding 56 listing and 18 cancellation cases
gives **352 cases in 27 classes**. The historical increments of 63 and 31
also include changes to older classes.

```powershell
# Executor and job processing (99)
.\mvnw.cmd "-Dtest=JobExecutionConfigurationTest,BoundedJobExecutorTest,JobRegistryTest,MatrixJobProcessorTest,JobServiceTest,JobServiceIntegrationTest" test

# HTTP API, security and OpenAPI (161)
.\mvnw.cmd "-Dtest=MatrixJobRequestParserTest,JobRateLimiterTest,JobRequestFilterTest,JobControllerTest,JobApiIntegrationTest,JobApiConcurrencyIntegrationTest,JobHttpTransportIntegrationTest,OpenApiDocumentationTest" test

# Concurrency and resource protection (18)
.\mvnw.cmd "-Dtest=JobLifecycleConcurrencyTest,JobQuotaConcurrencyTest,JobShutdownConcurrencyTest,JobRouteProtectionIntegrationTest,JobCapacityHttpIntegrationTest" test

# Listing (56)
.\mvnw.cmd "-Dtest=JobListQueryParserTest,JobListingTest,JobListingConcurrencyTest,JobListingIntegrationTest" test

# Combined regression, including all 22 OpenAPI cases (352)
.\mvnw.cmd "-Dtest=JobExecutionConfigurationTest,BoundedJobExecutorTest,JobRegistryTest,MatrixJobProcessorTest,JobServiceTest,JobServiceIntegrationTest,MatrixJobRequestParserTest,JobRateLimiterTest,JobRequestFilterTest,JobControllerTest,JobApiIntegrationTest,JobApiConcurrencyIntegrationTest,JobHttpTransportIntegrationTest,OpenApiDocumentationTest,JobLifecycleConcurrencyTest,JobQuotaConcurrencyTest,JobShutdownConcurrencyTest,JobRouteProtectionIntegrationTest,JobCapacityHttpIntegrationTest,JobListQueryParserTest,JobListingTest,JobListingConcurrencyTest,JobListingIntegrationTest,QueuedTaskCancellationTest,JobCancellationConcurrencyTest,JobCancellationShutdownTest,JobCancellationIntegrationTest" test

# Focused cancellation (18). To reproduce Step 6.3.7, run separately three times and inspect each result.
.\mvnw.cmd "-Dtest=QueuedTaskCancellationTest,JobCancellationConcurrencyTest,JobCancellationShutdownTest,JobCancellationIntegrationTest" test
```

Step 6.4.6 included cancellation in the combined run without three extra
cancellation runs. For an individual suite, pass just its class name to `-Dtest`. Inspect
the XML for the selected classes after each run. A focused run can leave
unrelated reports from earlier executions. Check failure, error, skip and
retry elements and investigate any unexpected worker or container failure.
The [JMH procedure](#jmh-compatibility) finishes with a clean standard build
for the authoritative inventory and coverage report.

### Frontend

From the repository root:

```powershell
cd frontend
npm.cmd ci
node scripts/generate-benchmark-data.mjs
git diff --exit-code -- src/data/benchmarkResults.ts
npm.cmd run test:coverage
npm.cmd run build
npm.cmd run lint
Invoke-Item coverage/index.html
cd ..
```

Expect 36 benchmark configurations derived from 360 archived measurement
observations, unchanged generated data, 330 passing Vitest tests, all global
V8 gates met and successful build and lint. See the [Step 6.5 chunk sizes](../frontend/README.md#step-65-local-bundle-observations).

From `frontend/`, the first command selects 31 authentication cases
(29 at Step 6.4). The second adds 33 Crypto form cases for 64 total.
The remaining commands select five Job client and hook files and four UI files.

```powershell
npm.cmd run test -- src/components/AuthIntegration.test.tsx
npm.cmd run test -- src/components/AuthIntegration.test.tsx src/components/crypto/CryptoForm.test.tsx
npm.cmd run test -- src/api/jobApi.test.ts src/api/jobErrors.test.ts
npm.cmd run test -- src/hooks/useJobs.test.tsx src/hooks/useJobActions.test.tsx src/hooks/useJobPolling.test.tsx
npm.cmd run test -- src/pages/JobsPage.test.tsx src/components/jobs
```

The Phase 5 build transformed 2,992 modules in 485 ms with
no large-chunk warning. Initial entry JS: 341.08 kB (110.77 kB gzip);
largest emitted JS chunk: 357.95 kB. These are observed build outputs,
not runtime latency measurements.

### Isolated browser E2E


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

Step 6.5.6 used a unique Compose project and a fresh volume with default
environment-file loading disabled. Only child processes that needed them
received temporary credentials. The application received no database root
credentials. The verified standard JAR served the loopback API after
MariaDB health, database identity and Flyway V1–V3 checks passed.

Discovery and execution each found 87 tests in eight specs. The fresh HTML
report's embedded JSON showed 87 distinct IDs with one passing result each,
zero skips, retries or flaky outcomes. The last-run record agreed. After
ownership checks and cleanup, independent inspection found no session
containers, networks, volumes, server processes, temporary credential
variables or listeners on 3307, 8081 and 5174. Pre-existing Docker resources
remained in place. The reusable project in the table has its own volume.

Step 6.4.6 used a disposable stack. Check ports first and choose a unique
Compose project and fresh volume. Disable default `.env` loading and pass
temporary credentials through the process environment only. Generate 32
random bytes for the JWT signing secret before Base64 encoding. Recheck
the SHA-256 of the standard build's `-app.jar` before startup. Verify the
MariaDB mount and health, database identity, all three Flyway migrations,
loopback listeners, server PID and HTTP 200 with `CryptoFlow` / `UP`.

After a console interruption, the fresh HTML report and `.last-run.json`
confirmed 87/87 unique Chromium tests passed with zero skips, retries or
flaky cases. The matching npm records showed exit 0 for discovery and the
full run. Independent checks of Compose labels, resource inventories,
process IDs and ports confirmed cleanup. Verify ownership before stopping
processes or removing the session's container, network and disposable
volume, including on failure. Preserve pre-existing resources and clear
temporary credentials. The reusable stack below keeps its named volume.

Step 6.3.7 verified the standard build's application JAR by SHA-256,
used a unique Compose project, a fresh volume and temporary process-scoped
credentials, and checked loopback listeners, database identity, migrations
and the status endpoint. Cleanup targeted only session-owned resources.
The steps below describe the reusable local stack.

Step 6.2.7 used a separate session-specific Compose project and temporary
credentials, checked `SELECT DATABASE()` for `cryptoflow_e2e` and reused the
verified application JAR. It checked backend liveness on 8081 before the
Chromium run and released the session's ports and disposable resources
afterward. The reusable local procedure below preserves its named volume.
Check for port and resource conflicts first. Never replace existing secrets
or remove another session's resources.

#### Start the isolated database

Run from the repository root (Windows PowerShell). The following example
generates random, test-only values only if the ignored file does not exist.
Keep the file when retaining the database volume; changing its database
passwords does not automatically reset an existing MariaDB volume. If the
credential file is missing while the E2E volume already exists, recover
the original credentials instead of generating replacements for that volume.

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

#### Start the isolated backend

Use the root terminal with the E2E environment loaded. Skip the packaging
line if the current standard build already produced the verified application JAR.

```powershell
.\mvnw.cmd "-DskipTests" package
java -jar target/cryptoflow-0.1.0-SNAPSHOT-app.jar "--spring.config.location=classpath:/application.properties,file:./e2e/application.properties" --server.address=127.0.0.1 --server.port=8081 --spring.datasource.url=jdbc:mariadb://127.0.0.1:3307/cryptoflow_e2e --spring.datasource.username=cryptoflow_e2e
```

The separate `e2e/application.properties` is intended to configure the E2E
data source, Flyway, JWT secret and schema validation. Verify the startup
log refers to the E2E database and the port is 8081. The E2E runner does
not start or shut down this JVM. Keep this terminal running.

#### Run the browser tests

In a separate terminal at the repository root:

```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:8081/api/v1/status"
cd frontend
npm.cmd ci
npx.cmd playwright install chromium
npm.cmd run test:e2e -- --list
npm.cmd run test:e2e
```

The expected complete result is 87 passing tests. Playwright starts
`vite.e2e.config.ts` on port 5174 and proxies `/api` to port 8081.
Ensure that port 5174 is available. Example focused and interactive runs:

```powershell
npm.cmd run test:e2e -- authentication.spec.ts
npm.cmd run test:e2e -- jobs.spec.ts public-routes.spec.ts responsive.spec.ts
npm.cmd run test:e2e:headed
npm.cmd run test:e2e:ui
npx.cmd playwright show-report
```

The HTML report is stored under `frontend/playwright-report/`;
failure artifacts are stored under `frontend/test-results/`. Neither is
committed. Trace data may include disposable test credentials and keys.

#### Stop the local E2E stack

Use Ctrl+C to stop Spring Boot (and any interactive Playwright report or
UI process). From the repository root:

```powershell
docker compose -p cryptoflow-e2e --env-file .env.e2e -f compose.e2e.yaml down
```

This preserves the named volume. Do not add `--volumes` for ordinary
local shutdown. Never delete the normal development database. CI uses
disposable credentials and removes its isolated volume at job cleanup.

### JMH compatibility

The `benchmark` Maven profile packages the JMH runner separately from
the Spring Boot application. It explicitly skips JaCoCo; it is not a
substitute for regular `clean verify`. Before building, stop the running
backend. From the repository root:

```powershell
.\mvnw.cmd -Pbenchmark clean verify
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar -l
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*MatrixMultiplicationBenchmark.*" -p size=4 -wi 1 -i 1 -w 1s -r 1s -f 1 -t 1 -prof gc -foe true
java -jar target/cryptoflow-0.1.0-SNAPSHOT-benchmarks.jar ".*Aes128Benchmark.*" -wi 1 -i 1 -w 1s -r 1s -f 1 -t 1 -prof gc -foe true
git diff --exit-code -- benchmarks/ frontend/src/data/benchmarkResults.ts
.\mvnw.cmd clean verify
```

Expected: executable benchmark JAR, discoverable matrix and AES
benchmarks, successful short executions, and no change to archived
benchmark data. These smoke runs check compatibility only, not
performance claims. The published 36 configurations and 360 observations
remain the archived baseline.

On 2026-12-29 Step 6.5.6 passed 769/769 in the benchmark profile with
JaCoCo skipped and 769/769 in the standard build with JaCoCo enabled.
Discovery found 5/5 methods within 30 seconds. Matrix and AES each completed
6/6 configurations within their separate 120-second deadlines (12/12 total).
The three dataset hashes matched. Regeneration from 36 archived configurations
and 360 primary observations reproduced the TypeScript file byte for byte.

On 2026-12-28 Step 6.4.6 passed 685/685 in the benchmark profile with
JaCoCo skipped by that profile. Discovery found 5/5 methods. Matrix and
AES each completed 6/6 smoke configurations (12/12 total). The discovery
deadline was 30 seconds and each smoke command had 120 seconds. All three
dataset hashes matched. Regeneration from the 36 archived configurations
and 360 primary observations reproduced the TypeScript file byte for byte.
The separate standard build passed 685/685 with JaCoCo enabled.

On 2026-12-27 Step 6.3.7 passed 658/658 with the benchmark profile,
discovered 5/5 methods and completed 6/6 matrix and 6/6 AES smoke
configurations (12/12). All three dataset hashes matched, including the
regenerated TypeScript data. The subsequent standard build passed 658/658
with JaCoCo enabled.

On 2026-12-25 Step 6.2.7 passed both 564-case builds, discovered all five
methods and completed six matrix and six AES smoke configurations. Both
archived JSON datasets and `frontend/src/data/benchmarkResults.ts` retained
their original hashes. Capture the profile's Surefire results before the
standard clean build replaces them and produces the final JaCoCo report.

The Phase 5 quality-gate checks reported JMH compatibility. The Phase 5
sign-off record did not include the final Step 5.7.5 smoke transcript.
Step 6.1.7 independently verified the commands above with tests enabled
in both builds. The previous shortcut `-Pbenchmark "-DskipTests"` omits
the profile regression and cannot reproduce the 324-test profile result.

JMH 1.37 listed matrix `preparation`, `evaluation` and `endToEnd`, each run
at size 4 with NAIVE and DYNAMIC. AES `encrypt` and `decrypt` each ran with
NAIVE, DYNAMIC and JCA. The commands write no result files. The archived
JSON files and generated frontend dataset retained their original hashes.

Keep Docker running for the final standard build. It replaces the benchmark
JAR with the normal build outputs, including the executable Spring Boot
`-app.jar`, and regenerates JaCoCo data and reports. Use the final Surefire
reports for the backend baseline.

## 5. Automated CI and merge protection

`.github/workflows/ci.yml` runs on pull requests targeting `main`, pushes
to `main` and manual workflow dispatch. Jobs use Ubuntu 24.04.

| Job | Verification |
|---|---|
| Backend Tests | Java 21, Docker, Maven Wrapper, `clean verify`, JaCoCo gates and nonempty coverage files |
| Frontend Checks | Node 26.15.0, `npm ci`, benchmark regeneration/diff, Vitest/V8 gates, production build, ESLint |
| Playwright E2E Tests | Java and Node, Chromium/system dependencies, normal app packaging, temporary credentials, isolated Compose DB, readiness, real-browser tests, cleanup |

The E2E job packages with tests skipped because the backend test job
runs them independently. Required report-file checks fail when an
expected file is missing or empty; coverage thresholds are enforced by
JaCoCo and Vitest themselves rather than duplicated in YAML.

### Reports and diagnostic artifacts

| Artifact | Generated location |
|---|---|
| Backend test reports | `target/surefire-reports/` |
| JaCoCo execution data | `target/jacoco.exec` |
| Backend HTML/XML coverage | `target/site/jacoco/index.html`, `target/site/jacoco/jacoco.xml` |
| Frontend HTML/JSON/LCOV coverage | `frontend/coverage/index.html`, `frontend/coverage/coverage-final.json`, `frontend/coverage/lcov.info` |
| Playwright HTML report | `frontend/playwright-report/` |
| Playwright failure artifacts | `frontend/test-results/` |
| CI E2E backend log (on failure) | Runner temporary directory |

CI uploads backend and frontend coverage and test diagnostics, the
Playwright report, and failure-specific Playwright artifacts/backend
logs. The configured retention is 14 days. Reports, generated build
output, dependency directories and local credentials are not committed.
Inspect traces locally where appropriate; they may contain disposable
test credentials and payloads.

### Branch protection and negative verification

The classic rule targets exactly `main` and requires pull requests, the
three successful job checks, an up-to-date branch, conversation resolution
and linear history. Force pushes and deletion are disallowed; bypass
is disabled in the configured policy. Human review approvals are not
mandatory for the single-maintainer workflow. Configure these settings
separately in new repositories/forks.

The earlier deliberate CI failure probe demonstrated failure detection,
diagnostic upload and recovery. Independent backend and frontend
temporary 100% threshold probes later caused their respective jobs to
fail and the PR to show **Merging is blocked**. The official thresholds
were restored for the accepted quality-gates change; PR #54 was
squash-merged as `6a75919`. Final successful local runs of both official
gates are recorded above. This demonstrates coverage enforcement, not
a separate test of direct-push/force-push rejection or every possible
branch-protection setting.

## 6. Troubleshooting

During Step 6.2.6 a MariaDB container startup reported a TLS certificate
that was not yet valid. Testcontainers retried startup and the 252-case
run passed with zero Surefire retries. The incident did not recur in
Step 6.2.7, Step 6.3.7 or Step 6.4.6. Its cause remains unconfirmed. If it recurs, compare
host and Docker UTC timestamps and inspect container logs without weakening TLS.
Record startup attempts separately from test retries.

Step 6.3.7 also observed Maven metadata HTTP 401 warnings during successful
Maven executions. These concerned metadata retrieval, separate from the
application's JWT authentication tests. The successful builds do not
establish that future metadata requests will succeed.

Step 6.4.6 recorded 41/41 successful MariaDB Testcontainers startups
across four successful Maven invocations. Eight metadata HTTP 401 warnings
(two per invocation) were non-blocking and concerned repository metadata.
Application login responses use a separate HTTP 401 contract. Springdoc also emitted startup warnings. Controlled tests
deliberately exercise invalid configuration, delegate failures and HikariCP
acquisition timeouts. Check each diagnostic against its test and the fresh
Surefire results before treating it as expected.

Step 6.5.6 recorded 47 successful MariaDB Testcontainers startups without
a recurrence of the historical TLS incident. Its cause remains unconfirmed.
Five successful Maven invocations produced ten repository metadata HTTP 401
warnings. Springdoc startup, Mockito self-attachment, JVM agent and class
sharing warnings, and Shade overlap warnings did not block the builds.
Four Playwright output lines matched a warning filter. Their full text was
unavailable for classification. The test report contained no errors.

The standard JAR's modification timestamp was in 1980. Freshness was
confirmed by its creation time during the clean build, a byte comparison
of all 128 packaged application classes and migrations against the new
build output, and a SHA-256 recheck before E2E startup.

| Symptom | Check |
|---|---|
| Maven fails before integration tests | Verify JDK 21, Docker Engine and Maven Wrapper; inspect Surefire output |
| JaCoCo report missing after benchmark build | Stop running JARs; run regular `clean verify` with Docker available |
| A coverage gate fails | Inspect uncovered code, add meaningful tests and rerun; do not lower the gate to conceal a regression |
| Benchmark generator produces a diff | Inspect the archived inputs and generated data; do not replace archived results with smoke data |
| PowerShell cannot execute npm scripts | Use `npm.cmd` and `npx.cmd` |
| E2E API is unreachable | Check DB health, backend readiness at 8081, Vite E2E port 5174 and proxy configuration |
| Missing E2E credentials | Check variable names include the digit in E2E, load the ignored file without printing values and preserve the existing DB password |
| Playwright browser missing | Run `npx.cmd playwright install chromium` in `frontend/` |
| E2E mismatch or timeout | Inspect HTML report/trace and API responses; fix the actual cause instead of simply increasing timeouts |
| Unexpected tracked files | Check `git status --short` and `git diff --check`; ensure build outputs, traces and credentials remain untracked |

## 7. Verification limits and future work

- The automated suites do not prove absence of defects or vulnerabilities.
- Coverage is execution coverage, not proof of assertion quality.
- Browser E2E is Chromium-only; broader browser/device coverage remains
  future work. Viewport emulation does not represent every physical device.
- Playwright did not force a queued cancellation race or require observing
  intermediate states for short jobs. Backend and MSW tests cover controlled
  cancellation and conflicts. Focus, naming and overflow checks leave full
  screen-reader and cross-browser certification open.
- The [concurrency review](CONCURRENCY.md#step-63-listing-and-cancellation-concurrency)
  distinguishes static identity checks from exercised shutdown orderings.
  The local suites did not measure production-scale load.
- Step 6.5 verified [selected HTTP/1.1 boundaries](CONCURRENCY.md#failure-precedence-and-recovery)
  and controlled concurrent requests. Proxy behavior, total network traffic,
  peak heap use and sustained load were outside the measurements.
- Step 6.4 verified [logical resource boundaries](CONCURRENCY.md#cross-workload-resource-boundaries)
  under controlled saturation. Neither these cases nor the dedicated
  context-close schedule establish physical isolation, immediate termination
  on client disconnect or coverage of every graceful shutdown ordering.
- Step 6.2 checked job capacity, mixed traffic and a targeted Tomcat
  transport boundary. See [job limitations](ASYNC_JOBS.md#14-known-limitations)
  for the remaining deployment and load-testing gaps.
- Phase 6.1 covered bounded concurrency with MockMvc and MariaDB.
  [Outstanding work](CONCURRENCY.md#15-known-limitations-and-future-work)
  includes real server load, multi-instance deployments and storage failures.
  Security auditing and operational observability require separate verification.
- JMH smoke runs are not statistically robust performance measurements,
  and archived measurements should not be presented as new full-stack data.

## 8. Final sign-off

The checklist below records the Phase 5.7 documentation handoff. At that
point the final PR checks, squash merge, main synchronization and branch
cleanup still needed confirmation. The [Phase 6.1 local verification](#phase-61-local-verification)
is a separate record.

- [x] Backend regression: 251/251; JaCoCo gates passed.
- [x] Frontend regression: 192/192; V8 gates, build and lint passed.
- [x] Isolated browser regression: 75/75 (developer-reported).
- [ ] Confirm final JMH compatibility smoke output (earlier compatibility passed).
- [ ] Review documentation changes and confirm only documentation is staged.
- [ ] Confirm all three CI jobs on the final documentation PR commit.
- [ ] Squash merge, verify main CI, and confirm a clean synchronized branch.
