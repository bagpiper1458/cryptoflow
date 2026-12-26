# CryptoFlow Asynchronous Matrix Verification Jobs

## 1. Overview and Motivation

Step 6.2 lets an authenticated client compare two matrix multiplication
strategies over a bounded batch of vectors. Submit one command, save the
returned job URI and poll it until the comparison finishes. This keeps
the request thread available while limiting how much CPU work can run
or wait in one application instance.

## 2. Design Decisions and Scope

### 2.1 Why Matrix Verification

The server controls matrix dimensions, input generation and batch size.
Each job can do enough repeated computation to exercise queueing and
backpressure without accepting arbitrary datasets or running JMH.

### 2.2 Synchronous AES-GCM Compatibility

Encryption and decryption still run synchronously through `CryptoService`
and JCA AES-GCM. Successful requests write crypto operation metadata.
Matrix workers use the research multipliers directly. They never invoke
experimental AES, process encryption requests or write crypto history.

### 2.3 Single-Instance Execution Model

A dedicated Java 21 pool runs CPU work on fixed platform threads. One JVM
owns the queue, registry and rate limits. Jobs have no database table,
external broker or automatic retry. Restart discards the entire job history.

## 3. Architecture

### 3.1 Request Processing

The diagram follows the two matched job routes. A filter can reject a
request before it reaches the next stage.

```mermaid
flowchart TD
    A[Job request] --> G[Global route rate limit]
    G --> B[Bearer JWT authentication and user lookup]
    B --> Z[AuthorizationFilter]
    Z --> U[Per-user route rate limit]
    U --> V[Check query and headers, bound POST body]
    V --> C[JobController]
    C -->|POST parse command| S[JobService.submit]
    C -->|GET validate UUID| F[JobService.findOwned]
    F --> R[JobRegistry]
    S -->|Reserve and later bind or roll back| R
    S -->|Submit outside registry lock| E[BoundedJobExecutor]
    E --> W[Worker calls JobService.execute]
    W -->|Check dispatch deadline and record start| R
    W -->|If started| P[MatrixJobProcessor]
    P -->|Return result or throw| W
    W -->|Publish pending outcome| R
    D[JobService shutdown] -->|Stop admission| R
    D -->|Shut down pool| E
    E -->|ShutdownReport| D
    D -->|Reconcile drained handles| R
```

### 3.2 Background Execution

The submitting thread reserves a ticket and hands the executor a task
with the ticket and immutable command. A worker can start before the
submitter sees a handle. Polling reads an owner-scoped snapshot without
waiting for the calculation.

### 3.3 Component Responsibilities

| Component | Responsibility |
|---|---|
| [JobController](../src/main/java/io/github/bagpiper1458/cryptoflow/controller/JobController.java) | Map the verified principal, parse bounded input and return public DTOs |
| [JobService](../src/main/java/io/github/bagpiper1458/cryptoflow/job/JobService.java) | Coordinate reservation, submission, worker outcomes and shutdown |
| [JobRegistry](../src/main/java/io/github/bagpiper1458/cryptoflow/job/JobRegistry.java) | Protect ownership, quotas, transitions, snapshots and expiry |
| [BoundedJobExecutor](../src/main/java/io/github/bagpiper1458/cryptoflow/job/BoundedJobExecutor.java) | Admit tasks, identify each submission and report shutdown |
| [MatrixJobProcessor](../src/main/java/io/github/bagpiper1458/cryptoflow/job/MatrixJobProcessor.java) | Generate fixtures, compare results and check execution limits |

## 4. Matrix Verification Workload

### 4.1 Supported Matrix Types and Dimensions

Each [command](../src/main/java/io/github/bagpiper1458/cryptoflow/job/MatrixJobCommand.java)
describes a square matrix over GF(2^8). All four fields are required.

| Field | JSON type | Allowed values |
|---|---|---|
| `matrixType` | string | `TOEPLITZ`, `CIRCULANT` |
| `dimension` | integer | 64, 128, 256, 512 |
| `vectorCount` | integer | 1 through 256 inclusive |
| `fixtureId` | string | `STANDARD_1`, `IDENTITY` |

### 4.2 Server-Defined Fixtures

A job-local `Random(42L + size)` generates reproducible byte-valued research
inputs. `STANDARD_1` generates coefficients. `IDENTITY` uses a leading one
and zeros for the remaining coefficients. Both generate test vectors.
Clients cannot set a seed. This generator is independent of AES-GCM randomness.

### 4.3 Preparation and Evaluation

Circulant preparation takes the first column. Toeplitz preparation also
takes a first row sharing the corner value. The worker prepares the Naive
and Dynamic matrices once each and compares both outputs for each vector
in sequence. There is no nested parallelism.

### 4.4 Verification Results and Mismatches

A mismatch sets `allMatched` to false and evaluation continues. A completed
comparison still succeeds. Agreement alone cannot establish mathematical
correctness, so the processor tests also use independent reference calculations.

## 5. REST API Contracts

### 5.1 Authentication Requirements

Use an authenticated session in Swagger UI under **Asynchronous Jobs**.
Both requests require a valid bearer JWT. These examples omit credentials
and use a synthetic UUID. Use the URI returned by your own submission.

### 5.2 Submit a Matrix Verification Job

```http
POST /api/v1/jobs/matrix HTTP/1.1
Content-Type: application/json

{"matrixType":"TOEPLITZ","dimension":128,"vectorCount":16,"fixtureId":"STANDARD_1"}
```

```http
HTTP/1.1 202 Accepted
Location: /api/v1/jobs/00000000-0000-4000-8000-000000000001
Cache-Control: no-store
Content-Type: application/json

{"jobId":"00000000-0000-4000-8000-000000000001","jobType":"MATRIX_VERIFICATION"}
```

`JobSubmissionResponse` contains only the UUID and job type. Acceptance
makes no promise about the current state. A fast job may already have finished.

### 5.3 Retrieve an Owned Job

```http
GET /api/v1/jobs/00000000-0000-4000-8000-000000000001 HTTP/1.1
Accept: application/json
```

An accessible job returns HTTP 200 with `Cache-Control: no-store`, including
when the job failed or was cancelled. A valid unknown, expired or foreign
UUID yields the same 404. Use the standard 8-4-4-4-12 hexadecimal UUID format.
Hex letter case is immaterial.

### 5.4 Request Validation

Both routes reject query strings. Supply one `application/json` content
type, optionally with UTF-8 charset. GET may omit it. Omit
`Content-Encoding` or use a single `identity` value. Repeated or ambiguous
content headers and compressed requests are unsupported.

The [request parser](../src/main/java/io/github/bagpiper1458/cryptoflow/validation/MatrixJobRequestParser.java)
accepts a single UTF-8 JSON object with each field exactly once. Names and
enum values are case-sensitive. Missing, null, unknown or duplicate fields,
extra JSON, decimals and quoted integers fail before reservation. No owner,
matrix data or execution overrides are accepted.

### 5.5 Response Schemas and Examples

A completed `JobStatusResponse` can look like this.

```json
{
  "jobId": "00000000-0000-4000-8000-000000000001",
  "jobType": "MATRIX_VERIFICATION",
  "status": "SUCCEEDED",
  "submittedAt": "2026-12-25T10:00:00Z",
  "startedAt": "2026-12-25T10:00:01Z",
  "completedAt": "2026-12-25T10:00:02Z",
  "expiresAt": "2026-12-25T10:05:02Z",
  "result": {
    "matrixType": "TOEPLITZ",
    "dimension": 128,
    "vectorsVerified": 16,
    "allMatched": true
  }
}
```

Every snapshot includes `jobId`, `jobType`, `status` and `submittedAt`.
The [response mapper](../src/main/java/io/github/bagpiper1458/cryptoflow/dto/job/JobStatusResponse.java)
omits null fields. Terminal timestamps are `completedAt` and `expiresAt`.

| Status | Additional fields |
|---|---|
| `QUEUED` | None |
| `RUNNING` | `startedAt` |
| `SUCCEEDED` | `startedAt`, terminal timestamps and `result` (`JobVerificationResult`) |
| `FAILED` | Terminal timestamps, `error` (`JobFailure`) and `startedAt` if started |
| `CANCELLED` | Terminal timestamps and `startedAt` if started |

## 6. Job Lifecycle

### 6.1 State Transition Diagram

```mermaid
stateDiagram-v2
    [*] --> QUEUED : Accepted
    QUEUED --> RUNNING : Dispatch within budget
    QUEUED --> FAILED : Queue timeout or abnormal completion before start
    QUEUED --> CANCELLED : Drained before dispatch
    RUNNING --> SUCCEEDED : Comparison completed
    RUNNING --> FAILED : Execution timeout or failure
    RUNNING --> CANCELLED : Worker stopped after interruption
    SUCCEEDED --> [*]
    FAILED --> [*]
    CANCELLED --> [*]
```

### 6.2 Permitted Transitions

The diagram shows logical states. A client may miss intermediate states
between polls. A rejected reservation has no public lifecycle. Terminal
states cannot be completed again or returned to the queue.

### 6.3 Submission and Completion Races

```mermaid
sequenceDiagram
    participant C as JobController
    participant S as JobService
    participant R as JobRegistry
    participant E as BoundedJobExecutor
    participant W as Worker
    C->>S: submit(owner, command)
    S->>R: reserve(owner)
    R->>R: Under lock check capacity and insert private ticket
    R-->>S: Ticket after releasing lock
    S->>E: submit(task)
    alt Rejected by executor
        E-->>S: RejectedExecutionException
        S->>R: reject(ticket) removes reservation
        S-->>C: Signal saturation or shutdown
    else Accepted
        par Worker may finish first
            E->>W: Dispatch task
            W->>R: start(ticket) checks queue time
            opt Started within budget
                W->>W: Compute outside registry lock
                W->>R: Publish pending outcome
            end
            W-->>E: Task body exits
        and Submitter receives handle
            E-->>S: TaskHandle
            S->>R: bind(ticket, handle) and refresh
            S-->>C: Return job UUID
        end
        Note over R,E: Binding or a later refresh confirms completion
    end
```

The accepted branch illustrates a dispatched task. If the queue budget has
elapsed, the start check records a pending failure and skips computation.
Shutdown can also drain an accepted task before dispatch. [Shutdown reconciliation](#12-shutdown-and-resource-cleanup)
covers both handle association orders.

### 6.4 Terminal Outcomes

The registry keeps pending outcomes private until completion is confirmed.
It then clears the handle and pending reference. Expiration removes a
terminal entry without introducing a sixth state.

## 7. Thread Safety and Atomic Admission

### 7.1 Registry Coordination

The registry refreshes completed tasks before reservation. Under one short
lock it checks whether admission is closed, expires old outcomes, checks
global and owner limits and inserts a unique ticket into a bounded
`HashMap`. Concurrent submissions cannot independently claim the last slot.

### 7.2 Active and Retained Quotas

A private reservation counts against capacity immediately. Owner lookup
hides unconfirmed reservations. Queued and running jobs remain active until
task completion is confirmed, even after the worker publishes an outcome.
A terminal job releases the active slot but still occupies retained capacity.

### 7.3 Executor Admission and Rejection

Submission occurs outside the registry lock. The executor makes the final
capacity decision. A completed handle does not guarantee an available worker
or queue slot. If submission throws, the service removes the reservation.
Rejected work never runs on the request thread.

### 7.4 Task Handle Association

Each submission has its own handle, even for repeated use of a runnable.
The worker uses the ticket immediately. Binding stores the returned handle
and refreshes the registry, covering completion before `submit` returns.

### 7.5 Completion Confirmation

A refresh collects done handles under the lock and inspects them outside it
with `await(Duration.ZERO)`. It checks the entry and handle identities again
under the lock before applying the outcome. A cancelled handle identifies a
drained submission. An exceptional task or missing outcome yields
`EXECUTION_FAILED`. A timeout or interrupted observation leaves completion
for another refresh and preserves interruption when applicable.

## 8. Resource Limits and Backpressure

### 8.1 Executor Configuration

[JobProperties](../src/main/java/io/github/bagpiper1458/cryptoflow/config/JobProperties.java)
validates the following properties under `cryptoflow.jobs.execution` at
binding and direct construction. Bounds are inclusive.

| Property | Default | Range |
|---|---:|---|
| `worker-count` | 2 | 1–32 |
| `queue-capacity` | 16 | 1–256 |
| `shutdown-grace-period` | 30s | 1ms–120s |
| `shutdown-final-wait` | 5s | 1ms–30s |

The fixed `ThreadPoolExecutor` uses an `ArrayBlockingQueue` and
`AbortPolicy`. With both default workers occupied and 16 tasks waiting,
another eligible submission encounters saturation.

### 8.2 Registry Capacity

| Scope | Fixed limit | Entries counted |
|---|---:|---|
| JVM | 256 | All reservations, active jobs and retained outcomes |
| Owner | 2 | Active jobs including provisional reservations |
| Owner | 32 | Active jobs plus unexpired terminal outcomes |

A reservation counts once in each applicable limit. These limits bound
metadata and owner occupancy independently of executor admission.

### 8.3 Request Body Limits

[JobRequestFilter](../src/main/java/io/github/bagpiper1458/cryptoflow/security/JobRequestFilter.java)
rejects a raw query string without parsing form parameters or reading the body.
For POST it rejects a declared length over **4,096 bytes**, then reads at
most 4,097 bytes to detect overflow even for unknown-length or chunked
input. Whitespace counts. MVC parses only the bounded request attribute.
A missing attribute fails closed with HTTP 500. Existing AES-GCM inputs
retain their own limits.

### 8.4 Global and Per-User Rate Limits

[JobRateLimiter](../src/main/java/io/github/bagpiper1458/cryptoflow/security/JobRateLimiter.java)
uses separate rolling 60-second windows per route. Each layer reads a
monotonic clock under its lock and atomically admits up to the available
budget, including bursts.

| Route | Global per JVM | Per authenticated owner |
|---|---:|---:|
| Submit | 120 | 10 |
| Poll | 600 | 60 |

An attempt admitted by a layer consumes that slot even if a later layer
rejects it. Invalid credentials can consume global capacity. Malformed input
can consume both budgets. Refusal by a full window does not extend that
window. When adding an owner the limiter reclaims keys only if both windows
are idle. At 1,024 live owner keys a new owner receives HTTP 503.

### 8.5 Saturation and Recovery

A client encountering a rate limit should respect `Retry-After`. Active
quota recovers as jobs finish, retained capacity as results expire, and
queue capacity as workers dispatch tasks. Each new POST can create another
job. Avoid blindly resubmitting after an uncertain network outcome.

## 9. Authentication and Ownership Isolation

### 9.1 JWT Validation

The existing resource server checks the HS256 signature, issuer
`cryptoflow`, audience `cryptoflow-api`, expiration and positive numeric
subject. The authentication converter checks that the user still exists.

### 9.2 Owner-Scoped Access

The controller derives the owner exclusively from the verified subject.
`findOwned` checks the owner even for a known UUID. Request headers, query
parameters and body fields cannot override ownership. A different valid
token for the same account shares its limits.

### 9.3 Security Filter Ordering

[SecurityConfiguration](../src/main/java/io/github/bagpiper1458/cryptoflow/config/SecurityConfiguration.java)
places `JobGlobalRateLimitFilter` before `BearerTokenAuthenticationFilter`
and `JobRequestFilter` after `AuthorizationFilter`. The job matchers apply
to initial requests on the specified methods and paths. GET of the literal
submission path is excluded from polling. Unlisted routes remain denied,
including trailing-slash variants.

### 9.4 Worker Context Isolation

Non-daemon platform workers named `cryptoflow-job-worker-` with a numeric
suffix disable inheritable thread-local inheritance. Tasks receive no JWT,
authentication object, security context, servlet request or managed entity.

### 9.5 Sensitive Data Handling

Use synthetic workloads. Snapshots omit owner IDs, task handles, vectors,
coefficients, exception objects and benchmark scores. Keep authorization
headers and request bodies out of logs. Matrix jobs need no cryptographic
keys, plaintext, ciphertext or AAD.

## 10. Error Handling

### 10.1 HTTP Error Responses

Handled request failures use `ApiErrorResponse` with `code` and `message`.
For example, an inaccessible job returns HTTP 404 with this body.

```json
{"code":"JOB_NOT_FOUND","message":"The requested job was not found."}
```

| HTTP | Code | Cause |
|---:|---|---|
| 400 | `MALFORMED_REQUEST` | Invalid UTF-8, JSON syntax, token type, unknown or duplicate field, or trailing data |
| 400 | `VALIDATION_FAILED` | Missing or null field, unsupported value, query string or malformed job UUID |
| 400 | `INVALID_AUTHENTICATION_REQUEST` | Invalid bearer authentication request |
| 401 | `UNAUTHORIZED` | Missing or invalid credentials, including an expired token |
| 403 | `FORBIDDEN` | Authorization denied |
| 404 | `JOB_NOT_FOUND` | Unknown, expired or owned by someone else |
| 413 | `JOB_REQUEST_TOO_LARGE` | Submission exceeds 4,096 bytes |
| 415 | `JOB_UNSUPPORTED_MEDIA_TYPE` | Unsupported or ambiguous content type or encoding |
| 429 | `JOB_RATE_LIMIT_EXCEEDED` | Global or owner request budget exhausted |
| 429 | `JOB_ACTIVE_LIMIT_EXCEEDED` | Owner active quota exhausted |
| 429 | `JOB_RETAINED_LIMIT_EXCEEDED` | Owner retention quota exhausted |
| 503 | `JOB_SERVICE_UNAVAILABLE` | Registry capacity, executor saturation, shutdown or full limiter storage |
| 500 | `JOB_OPERATION_FAILED` | Unexpected handled infrastructure or request processing failure |

### 10.2 Job Failure Outcomes

A successful GET of a `FAILED` job carries a nested `error` with a fixed
message and one of `QUEUE_TIMEOUT`, `EXECUTION_TIMEOUT` or `EXECUTION_FAILED`.
For example, the first code carries “The job exceeded its queue time limit.”
No stack trace or underlying exception message is returned.

### 10.3 Retry-After and Cache Headers

Job responses and handled errors use `Cache-Control: no-store`, including
authentication failures. Security challenges retain `WWW-Authenticate: Bearer`
with the sanitized `invalid_token` or `invalid_request` error where applicable.
Only rate-limit 429 responses include `Retry-After`, rounded up to whole
seconds with a minimum of one. Quota 429 and capacity 503 responses provide
no retry estimate. Only a successful submission provides `Location`.

## 11. Deadlines and Result Retention

### 11.1 Queue Deadline

The 30-second budget starts at reservation. At dispatch, elapsed time of
30 seconds or more yields `QUEUE_TIMEOUT` without starting computation.
An overdue task can remain queued and occupy capacity until dispatch.

### 11.2 Cooperative Execution Deadline

The separate 30-second execution budget starts at dispatch for a job that
can run. Checkpoints test interruption and elapsed time at entry, around
matrix preparations and after each multiplication. A single calculation
can overrun the budget before the next check. There is no hard timeout.

### 11.3 Monotonic Time and UTC Timestamps

Elapsed-time checks use monotonic ticks. The API displays UTC `Instant`
values, which can move with the wall clock. Do not infer elapsed budgets
from timestamp ordering.

### 11.4 Expiration and Opportunistic Cleanup

Terminal retention lasts five minutes from the recorded outcome, including
time before a later handle refresh. `expiresAt` is the recorded completion
time plus five minutes. Expired results are inaccessible. Physical removal
can happen later during reservation, lookup or shutdown reconciliation.
No per-job timer runs and active entries are never evicted to free space.

## 12. Shutdown and Resource Cleanup

### 12.1 Graceful Shutdown

Spring destroys the dependent `JobService` before the executor. Its
`@PreDestroy` method stops registry admission, then calls executor shutdown
outside the registry lock. One caller owns shutdown. Others can wait up to
the sum of both intervals for the shared report. An observer timeout or
interruption is separate from a completed report.

### 12.2 Forced Shutdown

If the orderly grace period expires or the owner is interrupted,
`shutdownNow()` requests interruption and drains waiting tasks. The pool
cancels each drained handle and waits up to the final budget. Interrupted
callers retain their interrupt status.

### 12.3 Never-Started Task Reconciliation

The service consumes `ShutdownReport.neverStartedTasks()` and matches
individual handles to reservations. Reconciliation records the drain time
once. A late bind can still recognize a cancelled handle. Repeated reports
do not release quotas twice. Running jobs retain active capacity until
their execution ends and completion is confirmed.

### 12.4 Incomplete Termination

An interrupt request cannot guarantee termination. A cooperating worker
records cancellation when it observes interruption. The shutdown report
describes the procedure's outcome. `isTerminated()` reflects the live pool
state and may change later. The service logs incomplete reconciliation
if its shutdown observation times out or is interrupted.

### 12.5 Process Restart Behavior

Restart loses reservations, queued work, snapshots and rate windows.
A replacement JVM cannot recover the previous JVM's jobs or deduplicate
submissions across restarts.

## 13. Testing and Reproducibility

### 13.1 Test Suite Inventory

Run the [focused and combined Maven selectors](TESTING.md#asynchronous-job-suites)
with JDK 21 and Docker. The 19 classes cover 94 executor and service cases,
144 API and OpenAPI cases and 14 additional concurrency cases. These 252
cases include 12 existing OpenAPI tests, giving 240 new backend cases.

### 13.2 Deterministic Concurrency Verification

Tests use worker gates, bounded waits and controlled business clocks
separate from real safety deadlines. They exercise late handle binding,
quota rollback, expiry, worker reuse, interruption and shutdown. Processor
tests cover both shapes at all four dimensions and a maximum-size batch.

### 13.3 HTTP and Transport Integration

MockMvc checks JWT access, alternate routes, mixed rate limits and response
headers. Embedded Tomcat accepts a valid 4,096-byte chunked submission and
rejects 4,097 bytes. The [HTTP capacity test](../src/test/java/io/github/bagpiper1458/cryptoflow/job/JobCapacityHttpIntegrationTest.java)
uses ten users and gates two running jobs with 16 waiting. It verifies
cross-owner 404s, saturation 503, active quota 429 and working synchronous
APIs under saturation. After a slot opens, one more submission succeeds.
The test checks processor invocations for all 19 accepted commands and
excludes both rejected commands. Database fixtures use isolated MariaDB.

### 13.4 Local Regression Results

On 2026-12-25 [Step 6.2.7](TESTING.md#phase-62-local-verification) passed
564 backend tests in 52 suites, including the 73 Step 6.1 cases, 192 Vitest
tests in eight files and 75 Playwright tests in seven specs. These 831
distinct cases are local results. Browser tests exercise the existing UI.

### 13.5 Coverage and Benchmark Compatibility

All six gates passed, including [JaCoCo](TESTING.md#phase-62-jacoco-results)
line coverage of 95.99% and branch coverage of 91.22%. The [benchmark profile](TESTING.md#jmh-compatibility)
passed the same backend tests. Five methods and 12 smoke configurations
verified runner compatibility. Archived performance data stayed unchanged.

## 14. Known Limitations

### 14.1 In-Memory Storage

There is no durable job history, public cancellation, listing or pagination.
Save the URI while the job is available. Expiry and restart can both yield 404.

### 14.2 Single-Instance Deployment

Instances share neither jobs nor limits. There is no distributed execution,
coordination, exactly-once guarantee or durable recovery.

### 14.3 Cooperative Cancellation

Slow or uncooperative code can outlive the execution or shutdown budget.
A worker can remain occupied while a deadline is pending observation.

### 14.4 Resource Protection Boundaries

A global window can temporarily deny legitimate traffic. These controls
apply to job routes only. Slow delivery, connection limits, proxy behavior
and production DDoS protection require separate deployment controls.

### 14.5 Load and Reliability Testing

The bounded local tests do not establish production throughput, prolonged
load tolerance, resilience to outages or readiness for public deployment.

## 15. Future Work

### 15.1 Step 6.3 Integration Boundaries

The [React application](../frontend/README.md#backend-api-integration)
has no job management UI. Step 6.3 requires separate requirements and
approval before frontend integration.

### 15.2 Extended Job Management

Listing, pagination and user-initiated cancellation would require decisions
about access control, races, retention and client behavior.

### 15.3 Long-Term Reliability Improvements

Evaluate sustained load, observability, persistence and distributed
coordination against deployment needs before choosing additional infrastructure.
