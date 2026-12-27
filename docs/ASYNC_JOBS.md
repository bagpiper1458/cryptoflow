# CryptoFlow Asynchronous Matrix Verification Jobs

## 1. Overview and Motivation

Step 6.2 introduced bounded comparisons of two matrix multiplication
strategies. Step 6.3 adds an owner-scoped list, filters, pagination and
queued cancellation. Use the [Matrix Jobs workspace](../frontend/README.md#matrix-job-management)
or the four [REST operations](#5-rest-api-contracts) to submit a batch
and inspect its outcome. Computation runs on dedicated workers.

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

Four endpoints share two request budgets. Each filter can reject a request
before it reaches the next stage.

```mermaid
flowchart TD
    A[Job request] --> G[Global SUBMIT or POLL window]
    G --> B[Bearer JWT authentication and user lookup]
    B --> Z[AuthorizationFilter]
    Z --> U[Owner window for the same budget]
    U --> V[Endpoint-specific query, headers and body checks]
    V --> C[JobController]
    C -->|POST matrix| S[JobService.submit]
    C -->|GET collection| L[JobService.listOwned]
    C -->|GET by UUID| F[JobService.findOwned]
    C -->|POST cancel| X[JobService.cancelOwned]
    F --> R[JobRegistry]
    L -->|Copy visible snapshots under lock| R
    R -->|List snapshots after unlock| P1[Filter, sort and page]
    X -->|Capture candidate and later reconcile| R
    X -->|Try exact removal outside registry lock| E[BoundedJobExecutor]
    S -->|Reserve and later bind or roll back| R
    S -->|Submit outside registry lock| E
    E --> W[Worker calls JobService.execute]
    W -->|Check dispatch deadline and record start| R
    W -->|If started| P[MatrixJobProcessor]
    P -->|Return result or throw| W
    W -->|Publish pending outcome| R
    R -->|Inspect completed handles outside lock| H[Future outcome]
    H -->|Revalidate identity and publish under lock| R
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
| [JobService](../src/main/java/io/github/bagpiper1458/cryptoflow/job/JobService.java) | Coordinate reservation, submission, reads, cancellation, worker outcomes and shutdown |
| [JobRegistry](../src/main/java/io/github/bagpiper1458/cryptoflow/job/JobRegistry.java) | Protect ownership, quotas, transitions, snapshots and expiry |
| [BoundedJobExecutor](../src/main/java/io/github/bagpiper1458/cryptoflow/job/BoundedJobExecutor.java) | Admit tasks, remove exact queued submissions and report shutdown |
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
All four operations require a bearer JWT. These examples omit credentials
and use a synthetic UUID. Use the URI returned by your own submission.

| Method | Path | Success | Budget |
|---|---|---|---|
| POST | `/api/v1/jobs/matrix` | 202, job ID and type, `Location` | SUBMIT |
| GET | `/api/v1/jobs` | 200, `JobPageResponse` | POLL |
| GET | `/api/v1/jobs/{jobId}` | 200, `JobStatusResponse` | POLL |
| POST | `/api/v1/jobs/{jobId}/cancel` | 200, confirmed `CANCELLED` snapshot | SUBMIT |

These four belong to the nine JWT-protected operations in the
[12-endpoint API](../README.md#rest-api). Three operations are public.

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

Only the collection GET accepts a query string. Listing and cancellation
require an empty body. Submission requires one `application/json` content
type, optionally with UTF-8 charset. The other operations may omit it.
Omit `Content-Encoding` or use a single `identity` value. Repeated or
ambiguous content headers and compressed requests are unsupported.

The [submission parser](../src/main/java/io/github/bagpiper1458/cryptoflow/validation/MatrixJobRequestParser.java)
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

### 5.6 List Owned Jobs

```http
GET /api/v1/jobs?page=0&size=10&status=RUNNING HTTP/1.1
```

| Parameter | Default | Accepted values |
|---|---|---|
| `page` | 0 | 0–31, zero-based |
| `size` | 10 | 1–32 |
| `status` | Omitted for all states | `QUEUED`, `RUNNING`, `SUCCEEDED`, `FAILED`, `CANCELLED` |

The [raw query parser](../src/main/java/io/github/bagpiper1458/cryptoflow/validation/JobListQueryParser.java)
accepts at most 256 ASCII characters. Use each key at most once, with
nonempty values and `&` separators. Unknown keys, owner or sort overrides,
percent encoding, signed numbers, leading zeros and lower-case states fail
validation. Omit the query entirely to use all defaults.

An owner with one queued job and no running jobs receives this filtered page.

```json
{
  "jobs": [],
  "page": 0,
  "size": 10,
  "totalElements": 0,
  "totalPages": 0,
  "hasNext": false,
  "activeCount": 1
}
```

Each row uses the same `JobStatusResponse` as detail retrieval.
`totalElements`, `totalPages` and `hasNext` describe the filtered set.
`activeCount` counts **all visible queued and running jobs for this owner**
before filtering or pagination. A valid offset beyond the last result
returns 200 with the requested page and size, an empty array, the actual
totals and `hasNext: false`. See [snapshot ordering](#76-owner-scoped-collection-snapshots).

### 5.7 Cancel a Queued Job

```http
POST /api/v1/jobs/00000000-0000-4000-8000-000000000001/cancel HTTP/1.1
Content-Length: 0
```

Send no query or body. HTTP 200 confirms a `CANCELLED` snapshot. Repeating
the request while that outcome is retained returns the original timestamps
and does not extend the five-minute lifetime. Cancellation never creates
another job or returns a `Location` header.

A `QUEUED` snapshot cannot guarantee removal. A worker may already have
taken the task. A 409 means cancellation could not be confirmed or the
job is running, succeeded or failed. Read the current snapshot before
deciding what to do next. Both detail and cancel return the same generic
404 for an unknown, expired or foreign UUID. During shutdown these lookup
and existing-state decisions still apply. A closed registry refuses a
new cancellation claim on otherwise eligible queued work with 503.

## 6. Job Lifecycle

### 6.1 State Transition Diagram

```mermaid
stateDiagram-v2
    [*] --> QUEUED : Accepted
    QUEUED --> RUNNING : Dispatch within budget
    QUEUED --> FAILED : Queue timeout or abnormal completion before start
    QUEUED --> CANCELLED : Confirmed public removal or shutdown drain
    RUNNING --> SUCCEEDED : Comparison completed
    RUNNING --> FAILED : Execution timeout or failure
    RUNNING --> CANCELLED : Internal interruption observed and task completion confirmed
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
    S->>E: Submit outside registry lock
    alt Rejected by executor
        E-->>S: RejectedExecutionException
        S->>R: reject(ticket) removes reservation
        S-->>C: Signal saturation or shutdown
    else Accepted
        par Worker may finish first
            E->>W: Dispatch task
            W->>R: Check queue deadline and record start or pending timeout
            opt Started within budget
                W->>W: Compute outside registry lock
                W->>R: Publish pending outcome
            end
            W-->>E: Task body exits
            E->>E: Complete Future
        and Submitter receives handle
            E-->>S: TaskHandle
            S->>R: bind(ticket, handle) and refresh
            S-->>C: Return job UUID
        end
        Note over R,E: A bind or later refresh can observe the completed handle
        opt Handle reports done
            R->>E: Inspect Future with zero wait outside registry lock
            E-->>R: Actual outcome
            R->>R: Under lock recheck entry and handle before publication
        end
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

### 6.5 Queued Cancellation and Dispatch Races

```mermaid
sequenceDiagram
    participant S as JobService
    participant R as JobRegistry
    participant E as BoundedJobExecutor
    participant O as Concurrent reader
    S->>R: cancelOwned with verified owner and UUID
    R->>R: Under lock capture eligible entry, ticket, owner and handle
    R->>E: Outside registry lock validate handle and try exact removal
    alt Removal wins
        E->>E: Free queue slot and publish PUBLIC_REMOVAL
        E->>E: Call cancel(false) and check actual Future outcome
        opt Cancellation unconfirmed and Future still incomplete
            E->>E: Complete removed task exceptionally
        end
        opt Reader observes completion before initiator reconciles
            O->>R: Refresh list or detail
            R->>E: Inspect completed Future outside lock
            E-->>R: Outcome and origin
            R->>R: Revalidate probe and publish once under lock
        end
        E-->>R: Confirmed cancellation or removal failure
    else Dispatch wins
        E-->>R: No queue removal
        R->>R: Refresh actual outcome without interrupting worker
    end
    R->>R: Recheck candidate under lock and preserve first terminal outcome
    R-->>S: Confirmed snapshot or refusal
```

This sequence follows an eligible candidate. A dispatched task can still
appear queued until the worker calls `start`. If cancellation requests
overlap, one can see a conflict before the winner confirms the outcome.
A later retry can then return the retained cancellation.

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
under the lock before applying the outcome. An exceptional task or missing
outcome yields `EXECUTION_FAILED`. A timeout or interrupted observation
leaves completion for another refresh and preserves interruption when
applicable. A done handle alone says nothing about pool termination.

### 7.6 Owner-Scoped Collection Snapshots

After refreshing completions, the registry expires old outcomes and copies
visible snapshots for the authenticated owner under one lock. Unbound
reservations remain private. Outside the lock, [JobPage](../src/main/java/io/github/bagpiper1458/cryptoflow/job/JobPage.java)
uses this immutable collection for all counts, filtering and pagination.
It orders by `submittedAt` descending, then canonical UUID string descending.
DTO mapping and serialization also happen outside the lock. A later request
takes a new snapshot. Inserts, status changes and expiry can shift offsets,
so traversing pages during changes may repeat or miss jobs.

### 7.7 Cancellation Identity and Provenance

The registry releases its lock after selecting a candidate. The executor
checks the handle's executor identity and exact submission reference.
Only a successful `pool.remove(task)` gives the caller exclusive removal
ownership. This frees a queue slot immediately and prevents processor
execution for that submission. A failed removal triggers re-observation
and cannot by itself cancel anything. Public cancellation never interrupts
a worker.

The exclusive remover publishes a volatile origin before Future cancellation.
`PUBLIC_REMOVAL` identifies public removal and `SHUTDOWN_DRAIN` identifies
work returned by `shutdownNow()`. A reader checks the actual Future outcome
before using the origin. The initiator checks entry, ticket and owner again,
and the exact handle if still active. Observers check the entry and handle.
The first valid terminal publication clears the handle and releases active
quota once. For public cancellation that publication sets the retention
clock. Retained capacity stays occupied until expiry and cleanup.

### 7.8 Exceptional Removal and Reconciliation

If `cancel(false)` throws after removal, the executor checks whether the
Future already confirms cancellation. If it remains incomplete, the executor
attempts exceptional completion. Without confirmed cancellation the removed
job becomes `FAILED` with `EXECUTION_FAILED` and the initiating operation
reports 500 `JOB_OPERATION_FAILED`. No work is requeued. A confirmed
cancellation already observed by another reader keeps its original outcome.
This fallback applies only after exclusive removal.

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
checks the raw query without servlet form parsing. For matrix submission
it rejects a declared length over **4,096 bytes**, then reads at most 4,097
bytes to detect overflow even with chunked input. Whitespace counts.
MVC parses only the bounded request attribute. For listing and cancellation
the filter rejects positive lengths immediately and otherwise reads at most
one byte to detect a nonempty body. Missing required validation attributes
fail closed with HTTP 500. AES-GCM inputs retain their own limits.

### 8.4 Global and Per-User Rate Limits

[JobRateLimiter](../src/main/java/io/github/bagpiper1458/cryptoflow/security/JobRateLimiter.java)
uses two shared rolling 60-second windows at each layer. Each layer reads a
monotonic clock under its lock and atomically admits up to the available
budget, including bursts.

| Shared budget | Global per JVM | Per authenticated owner |
|---|---:|---:|
| SUBMIT (submission and cancellation) | 120 | 10 |
| POLL (list and detail) | 600 | 60 |

An attempt admitted by a layer consumes that slot even if a later layer
rejects it. Invalid credentials can consume global capacity. Malformed input
can consume both budgets. Refusal by a full window does not extend that
window. When adding an owner the limiter reclaims keys only if both windows
are idle. At 1,024 live owner keys a new owner receives HTTP 503.

### 8.5 Saturation and Recovery

A client encountering a rate limit should respect `Retry-After`. Active
quota recovers as jobs finish, retained capacity as results expire, and
queue capacity on dispatch or removal. Each successful matrix submission
creates a job. Check the list after an uncertain network outcome before
submitting again.

## 9. Authentication and Ownership Isolation

### 9.1 JWT Validation

The existing resource server checks the HS256 signature, issuer
`cryptoflow`, audience `cryptoflow-api`, expiration and positive numeric
subject. The authentication converter checks that the user still exists.

### 9.2 Owner-Scoped Access

The controller derives the owner exclusively from the verified subject.
`findOwned`, `listOwned` and `cancelOwned` enforce ownership. Request headers, query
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
| 400 | `VALIDATION_FAILED` | Missing or null field, unsupported value, invalid query, forbidden body or malformed job UUID |
| 400 | `INVALID_AUTHENTICATION_REQUEST` | Invalid bearer authentication request |
| 401 | `UNAUTHORIZED` | Missing or invalid credentials, including an expired token |
| 403 | `FORBIDDEN` | Authorization denied |
| 404 | `JOB_NOT_FOUND` | Unknown, expired or owned by someone else |
| 409 | `JOB_NOT_CANCELLABLE` | Cancellation could not be confirmed or the job is no longer eligible |
| 413 | `JOB_REQUEST_TOO_LARGE` | Submission exceeds 4,096 bytes |
| 415 | `JOB_UNSUPPORTED_MEDIA_TYPE` | Unsupported or ambiguous content type or encoding |
| 429 | `JOB_RATE_LIMIT_EXCEEDED` | Global or owner request budget exhausted |
| 429 | `JOB_ACTIVE_LIMIT_EXCEEDED` | Submission would exceed the owner's active quota |
| 429 | `JOB_RETAINED_LIMIT_EXCEEDED` | Submission would exceed the owner's retained quota |
| 503 | `JOB_SERVICE_UNAVAILABLE` | Registry capacity, executor saturation, shutdown or full limiter storage |
| 500 | `JOB_OPERATION_FAILED` | Unexpected handled infrastructure or request processing failure |

Only submission checks job quotas and the 4,096-byte JSON limit.
Cancellation shares the request budget but reserves no additional job.
The [request rules](#54-request-validation) apply after authentication,
authorization and owner rate admission.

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
An overdue task still occupies capacity until dispatch, removal or drain.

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
can happen later during reservation, lookup, listing, cancellation or shutdown.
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
individual handles to reservations, excluding public removals. A drain and
a public remover cannot both take the same queue element. Reconciliation
records the drain time once. A late bind can still recognize a drained
Future by its outcome and origin. Repeated reports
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
with JDK 21 and Docker. At Step 6.2 the 19 classes covered 94 executor and service cases,
144 API and OpenAPI cases and 14 additional concurrency cases. These 252
cases include 12 existing OpenAPI tests, giving 240 new backend cases.

### 13.2 Deterministic Concurrency Verification

Tests use worker gates, bounded waits and controlled business clocks
separate from real safety deadlines. They exercise late handle binding,
quota rollback, expiry, worker reuse, interruption and shutdown. Processor
tests cover both shapes at all four dimensions and a maximum-size batch.

### 13.3 HTTP and Transport Integration

MockMvc checks JWT access, alternate routes, mixed rate limits and response
headers. Embedded Tomcat checks empty-body rules for listing and cancellation,
including chunked rejection. It accepts a valid 4,096-byte chunked submission and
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
distinct cases were local results. Browser tests then covered the pre-Jobs UI.

### 13.5 Coverage and Benchmark Compatibility

At Step 6.2 all six gates passed, including [JaCoCo](TESTING.md#phase-62-jacoco-results)
line coverage of 95.99% and branch coverage of 91.22%. The [benchmark profile](TESTING.md#jmh-compatibility)
passed the same backend tests. Five methods and 12 smoke configurations
verified runner compatibility. Archived performance data stayed unchanged.

### 13.6 Step 6.3 Local Verification

On 2026-12-27 (UTC+08:00) the [local regression](TESTING.md#phase-63-local-verification)
passed 1,068 distinct cases and six gates. The original 19 classes now
cover 272 cases. Four listing and four cancellation classes bring the
combined run to 346/346 in 27 classes. Three separate 18/18 cancellation
runs repeat cases already included. See the [concurrency evidence](CONCURRENCY.md#step-63-listing-and-cancellation-concurrency)
for the boundaries of the race tests.

## 14. Known Limitations

### 14.1 In-Memory Storage

Listing and pagination cover only the current owner's visible in-memory jobs.
Save the URI while the job is available. Expiry and restart can both yield 404.

### 14.2 Single-Instance Deployment

Instances share neither jobs nor limits. There is no distributed execution,
coordination, exactly-once guarantee or durable recovery.

### 14.3 Cooperative Cancellation

Public cancellation stops at queue removal. Running jobs have no public
cancellation operation. Slow or uncooperative code can outlive the execution or shutdown budget.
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

Step 6.3 delivered the protected [React workspace](../frontend/README.md#matrix-job-management),
owner-scoped listing, status filtering, pagination and queued cancellation.
The browser coordinates reads within a mounted page only.

### 15.2 Extended Job Management

Running-task cancellation and durable history would require separate
decisions about safe termination, ownership and retention.

### 15.3 Long-Term Reliability Improvements

Evaluate sustained load, observability, persistence and distributed
coordination against deployment needs before choosing additional infrastructure.
