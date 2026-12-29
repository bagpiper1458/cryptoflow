# CryptoFlow — Concurrency and Thread Safety

## 1. Overview and objectives

Phase 6.1 examined whether concurrent requests can mix user identities,
corrupt cryptographic results, lose successful writes or expose uncommitted
operations. The reviews and 73 tests found no defect requiring a production
change within the scope below. The [local regression record](TESTING.md#phase-61-local-verification)
is dated 2026-12-25 (UTC+08:00).

The tests exercise selected schedules. A passing run cannot establish
thread safety for every possible interleaving. Step 6.1 kept the existing
transaction settings and added no production locks. The eight suites and
their timings below describe that phase.

### Step 6.2 concurrency boundaries

The [asynchronous job service](ASYNC_JOBS.md) introduces shared, mutable
state for matrix verification. Short synchronized sections protect registry
reservations and rate-limit windows. The executor coordinates shutdown
separately. Matrix computation takes place outside those critical sections.

| Concern | Step 6.1 synchronous APIs | Step 6.2 matrix jobs |
|---|---|---|
| Execution | Request thread, per-call JCA cipher | Dedicated platform workers and bounded queue |
| Ownership | JWT principal and database user ID | Verified owner ID and private job snapshots |
| Consistency | MariaDB transactions and rollback | Atomic reservation, rejection rollback and confirmed task completion |
| Lifetime | Persisted operation metadata | In-memory outcomes with five-minute retention |
| Failure recovery | Transaction and security context cleanup | Quota recovery, worker reuse and shutdown reconciliation |

The [Step 6.2 regression](TESTING.md#phase-62-local-verification) retained all
73 cases. Its [additional suites](TESTING.md#asynchronous-job-suites) exercise
concurrent polling, executor saturation, deadline checkpoints and both
graceful and forced shutdown. The original AES-GCM APIs remain synchronous.

### Step 6.3 listing and cancellation concurrency

Listing takes one immutable snapshot of the authenticated owner's visible
jobs. The registry copies entries under its lock. Counting active jobs,
filtering, sorting, paging and mapping responses happen after unlock.
An unconfirmed reservation consumes quota but stays private.

[Queued cancellation](ASYNC_JOBS.md#65-queued-cancellation-and-dispatch-races)
has several distinct points of coordination.

| Event | What becomes true |
|---|---|
| Candidate selected under lock | Entry, ticket, owner and handle identify the submission. A worker can still dispatch it. |
| Exact queue removal outside the lock | The slot is reusable immediately and this submission cannot execute. If dispatch wins, removal fails even before the worker records its start. |
| Future resolved | The remover publishes `PUBLIC_REMOVAL` or `SHUTDOWN_DRAIN` before cancellation becomes observable. Readers inspect the actual outcome outside the lock. |
| First valid terminal publication | The registry rechecks identity and releases active quota once. A concurrent detail or list reader can finish reconciliation first. |
| Expiration and cleanup | Retained capacity recovers after the five-minute lifetime. A repeated cancellation preserves the original outcome time. |

Public cancellation cannot interrupt a running computation. Shutdown can
request interruption. Only actual pool termination confirms workers have
exited. See [identity and fallback rules](ASYNC_JOBS.md#77-cancellation-identity-and-provenance).

The Step 6.3.7 [27-class run](TESTING.md#asynchronous-job-suites) included
these examples of bounded, controlled interleavings.

| Test | Evidence |
|---|---|
| [QueuedTaskCancellationTest](../src/test/java/io/github/bagpiper1458/cryptoflow/job/QueuedTaskCancellationTest.java) | Repeated runnable submissions have separate identities. A blocked worker leaves the recovered queue slot available. |
| [JobCancellationConcurrencyTest](../src/test/java/io/github/bagpiper1458/cryptoflow/job/JobCancellationConcurrencyTest.java) | Dispatch before registry start, competing removers, observers before the initiator and quota recovery |
| [JobCancellationShutdownTest](../src/test/java/io/github/bagpiper1458/cryptoflow/job/JobCancellationShutdownTest.java) | Graceful shutdown after confirmed public removal and forced drain of another candidate |

The graceful case starts with cancellation already confirmed. It leaves
other simultaneous orderings open. Protection against replacing an entry
with another using the same UUID rests on static inspection of the
[identity checks](../src/main/java/io/github/bagpiper1458/cryptoflow/job/JobRegistry.java).
The tests did not force that replacement. These examples cover specific
schedules and make no claim of exhaustive race or historical scenario-ID coverage.

### Step 6.4 password work admission

#### Configuration and scope

Registration and login share one [PasswordWorkLimiter](../src/main/java/io/github/bagpiper1458/cryptoflow/service/PasswordWorkLimiter.java)
per application instance. It bounds the number of simultaneous request-time
BCrypt calls. It sets no requests-per-minute limit and provides no FIFO
guarantee. Validation and database lookups can still consume request
threads and connections before admission.

[AuthenticationResourceProperties](../src/main/java/io/github/bagpiper1458/cryptoflow/config/AuthenticationResourceProperties.java)
binds `cryptoflow.resources.authentication.max-concurrent-password-operations`
at startup. The integer defaults to **4** and accepts **1–32** inclusive.
Invalid settings fail startup. The record constructor also checks the range.
[PasswordConfiguration](../src/main/java/io/github/bagpiper1458/cryptoflow/config/PasswordConfiguration.java)
wires the singleton to the existing BCrypt encoder at cost 12. Capacity is
fixed for the life of the instance. Four is a design choice pending load tests.

#### Registration and login lifecycle

**Authentication Resource Admission and Lifecycle** shows how both paths use one permit per admitted call.

```mermaid
flowchart TD
    Register["Register"] --> RegCheck{"Valid registration?"}
    RegCheck -->|No| Invalid["Existing input or credential error"]
    RegCheck -->|Yes| Exists{"Normalized username in database?"}
    Exists -->|Yes| Duplicate["409 Duplicate username"]
    Exists -->|No| Encode["Select encode"]
    Login["Login"] --> LoginCheck{"Valid login input?"}
    LoginCheck -->|No| Invalid
    LoginCheck -->|Yes| Lookup["Look up normalized username"]
    Lookup -->|Found| Real["Select stored hash for matches"]
    Lookup -->|Missing| Dummy["Select dummy hash for matches"]
    Encode --> Admit{"PasswordWorkLimiter: tryAcquire()"}
    Real --> Admit
    Dummy --> Admit
    Admit -->|Unavailable| Busy["503 AUTH_SERVICE_UNAVAILABLE"]
    Admit -->|Acquired| Work["Synchronous BCrypt on the calling thread"]
    Work -->|Returns or throws| Release["Release one permit in finally"]
    Release --> Outcome{"Delegate outcome"}
    Outcome -->|Threw| Propagate["Propagate original failure"]
    Outcome -->|Encoded| Save["Create user and call saveAndFlush"]
    Save -->|Committed| Created["201 Created"]
    Save -->|Confirmed duplicate| Duplicate
    Outcome -->|Compared| Valid{"User exists and password matches?"}
    Valid -->|No| Denied["401 INVALID_CREDENTIALS"]
    Valid -->|Yes| Issue["Generate JWT and return 200 on success"]
```

[LoginService](../src/main/java/io/github/bagpiper1458/cryptoflow/service/LoginService.java)
creates the dummy hash once during initialization using the raw encoder.
At request time both hash choices go through the same limited `matches` call.
A successful comparison alone cannot authenticate a missing user. The
credential decision and token generation follow permit release.

#### Failure and interruption semantics

`Semaphore.tryAcquire()` returns immediately. A refusal skips the delegate
and returns the [authentication 503](../README.md#authentication-api-contract)
without saving a user or issuing a JWT. Only an admitted call executes the
`finally` block. The limiter adds no executor, waiting queue or scheduler.

[PasswordWorkLimiterTest](../src/test/java/io/github/bagpiper1458/cryptoflow/service/PasswordWorkLimiterTest.java)
uses replacement work to check that each slot returns exactly once after a
normal result, a runtime exception or a controlled `Error`. The original
failure propagates. An interrupt request leaves the slot occupied until the
delegate exits. The limiter preserves an existing interrupt flag. A client
timeout or disconnect cannot establish that server-side work has ended.

#### Cross-workload resource boundaries

The **Cross-Workload Resource Boundaries** diagram separates admission decisions from the infrastructure shared by all three workloads.

```mermaid
flowchart LR
    subgraph JVM["One JVM: shared heap and CPU scheduling"]
        HTTP["Shared Tomcat request threads and Spring Security"]
        HTTP -->|Register or login| Auth["Validate and look up user"]
        Auth --> Limit["Shared password permits"]
        Limit --> BCrypt["Synchronous BCrypt"]
        BCrypt -->|After release| Finish["Persist registration or decide login"]
        HTTP -->|Other protected APIs| JWT["JWT and user lookup"]
        JWT --> Crypto["Synchronous JCA AES-GCM"]
        JWT --> Reads["Profile and operation queries"]
        HTTP -->|Job routes| Global["Global Job rate check"]
        Global --> Owner["JWT, user lookup and authorization"]
        Owner --> Check["Owner rate check and request validation"]
        Check -->|Submit| Reserve["Registry reservation and quotas"]
        Reserve -->|Outside registry lock| Pool["Bounded executor: workers and queue"]
        Pool --> Worker["Matrix verification"]
        Check -->|List, detail or cancel| Manage["Owner-scoped Job service"]
        Auth -.-> Data["Shared JPA and HikariCP"]
        Finish -.->|Registration| Data
        JWT -.-> Data
        Owner -.-> Data
        Crypto -.->|Successful operation| Data
        Reads -.-> Data
    end
    Data --> DB["MariaDB"]
```

Solid arrows show the main request and execution paths. Dotted arrows
show which operations access the database. The [Job limits](ASYNC_JOBS.md#8-resource-limits-and-backpressure)
apply independently of password permits. A rejected executor submission
rolls back the reservation. Matrix computation runs on dedicated workers
and writes no crypto operation history. The services still compete for CPU,
heap, servlet threads on request paths and connections on database paths.

[ResourceIsolationConcurrencyTest](../src/test/java/io/github/bagpiper1458/cryptoflow/controller/ResourceIsolationConcurrencyTest.java)
held a registration in a two-slot test configuration and reused the other
slot for three login rounds. With both slots occupied, excess authentication
requests failed. Using previously issued tokens, the test exercised profile
reads, an AES-GCM round trip, persisted history, statistics and owner
isolation. Public status remained available. Two real matrix submissions
queued and succeeded. A third hit the active quota. Only Job requests
accounted for the observed SUBMIT and POLL calls at both rate-limit layers.

#### Controlled context closure

A separate one-slot Spring context signalled `ContextClosedEvent` while
an admitted delegate was blocked. The test probed the captured limiter
during close and again after close returned. It rejected both probes until
the delegate exited, then accepted more work. This checks permit accounting
on that reference. HTTP admission during shutdown and other graceful
shutdown schedules remain outside the test. See also [Job shutdown](ASYNC_JOBS.md#12-shutdown-and-resource-cleanup).

### Step 6.5 request size and workload boundaries

#### Endpoint-specific JSON body limits

[JsonRequestSizeFilter](../src/main/java/io/github/bagpiper1458/cryptoflow/security/JsonRequestSizeFilter.java)
runs once in the security chain for initial requests to four POST operations.
The fixed caps count servlet body bytes, including whitespace, escapes and
encoding overhead. The filter leaves other methods and paths unread.

| POST routes under `/api/v1` | Accepted body bytes | Maximum bytes probed |
|---|---:|---:|
| `/auth/register`, `/auth/login` | 4,096 | 4,097 |
| `/crypto/encrypt`, `/crypto/decrypt` | 393,216 (384 KiB) | 393,217 |

Matrix submission keeps its [separate Job limit](ASYNC_JOBS.md#83-request-body-limits).
See the [API contract](../README.md#json-request-body-limits) for response messages.

#### Bounded JSON request processing

The diagram shows the relevant filters in [security-chain order](../src/main/java/io/github/bagpiper1458/cryptoflow/config/SecurityConfiguration.java).
Bearer authentication can query the user repository before any body check.
Missing credentials on protected Crypto routes and invalid bearer tokens,
even on public login, can therefore produce HTTP 401 before HTTP 413.

```mermaid
flowchart TD
    Client["HTTP request"] --> Tomcat["Embedded Tomcat<br/>HTTP framing"]
    Tomcat --> Global["JobGlobalRateLimitFilter<br/>Job routes only"]
    Global -->|Budget exhausted| Rate["429 Job rate rejection"]
    Global -->|Admitted or not applicable| Bearer["BearerTokenAuthenticationFilter"]
    Bearer -->|Rejected token| SecurityError["Existing security error"]
    Bearer -->|Valid or absent token| Authz["AuthorizationFilter"]
    Authz -->|Denied| SecurityError
    Authz -->|Allowed| Jobs["JobRequestFilter<br/>Job owner and input checks"]
    Jobs -->|Rejected Job request| JobError["Existing Job error contract"]
    Jobs -->|Admitted or not applicable| Filter["JsonRequestSizeFilter"]
    Filter --> Target{"Initial request to a targeted POST?"}
    Target -->|No| Other["Continue existing processing"]
    Target -->|Yes| Limit["Select 4096 or 393216 bytes"]
    Limit --> Media{"Explicitly unsupported media or encoding?"}
    Media -->|Yes| Unsupported["415 UNSUPPORTED_REQUEST_MEDIA_TYPE"]
    Media -->|No| Declared{"Declared length exceeds limit?"}
    Declared -->|Yes| Large["413 REQUEST_TOO_LARGE"]
    Declared -->|No or unknown| Read["Read at most limit plus one byte"]
    Read -->|I/O failure| Transport["Propagate read failure without MVC dispatch"]
    Read -->|Completed| Actual{"Actual bytes exceed limit?"}
    Actual -->|Yes| Large
    Actual -->|No| Short{"Shorter than declared length?"}
    Short -->|Yes| Transport
    Short -->|No| Wrapper["BoundedJsonRequest<br/>Original bytes and one synchronous cursor"]
    Wrapper --> MVC["Spring MVC and Jackson binding"]
    MVC -->|Unreadable JSON| Malformed["400 MALFORMED_REQUEST"]
    MVC -->|Bound| DTO["DTO Bean Validation"]
    DTO -->|Rejected| Invalid["400 VALIDATION_FAILED"]
    DTO -->|Valid| Controller["Controller and application workload checks"]
```

The filter accepts an absent `Content-Encoding` or one case-insensitive
`identity` value. It rejects other encodings, lists, duplicate encoding
headers and explicitly incompatible media types before checking length.
It does not decompress input. Missing, blank or unparseable content types
leave media and charset diagnostics to MVC if the body passes the size check.

A declared length over the cap fails without opening the stream. Otherwise
`readNBytes(Math.addExact(limit, 1))` checks the bytes supplied by Tomcat,
including fragmented reads and chunked bodies with unknown length. The
extra byte detects overflow. At exactly the cap, parsing and validation
still apply. The filter never reinterprets HTTP framing.

[BoundedJsonRequest](../src/main/java/io/github/bagpiper1458/cryptoflow/security/BoundedJsonRequest.java)
passes the accepted bytes and unchanged headers to MVC. Each request owns
one synchronous cursor. The reader and input stream are mutually exclusive.
The reader honors the request encoding with the servlet fallback of
ISO-8859-1. Jackson can consume the original bytes directly. The stream
reports completion at EOF and rejects asynchronous read listeners.

#### Layered request and workload protection

This view expands the four JSON POSTs and matrix submission. It omits
unrelated routes and the common parsing failures shown above. Dotted
arrows indicate possible database access.

```mermaid
flowchart TD
    Request["HTTP request"] --> Global["Job global rate check<br/>Job routes only"]
    Global -->|Job budget exhausted| Rate["429 JOB_RATE_LIMIT_EXCEEDED"]
    Global -->|Admitted or not applicable| Security["Bearer authentication and authorization"]
    Security -->|Rejected| Denied["Existing security response"]
    Security -->|Allowed| Routes{"Operation group"}
    Routes -->|Register or login| AuthBody["JSON gate<br/>4096 bytes"]
    Routes -->|Encrypt or decrypt| CryptoBody["JSON gate<br/>393216 bytes"]
    Routes -->|Matrix submission| Owner["JobRequestFilter<br/>Owner SUBMIT budget"]
    AuthBody -->|Rejected| Error["Application 413 or 415"]
    CryptoBody -->|Rejected| Error
    AuthBody -->|Accepted| AuthDTO["MVC binding and DTO validation"]
    AuthDTO -->|Valid| Auth["AuthController to AuthService or LoginService<br/>Validate and look up username"]
    Auth -->|Existing registration| Duplicate["409 USERNAME_ALREADY_EXISTS"]
    Auth -->|Encode or verify real or dummy hash| Permit{"Shared password permit available?"}
    Permit -->|No| Busy["503 AUTH_SERVICE_UNAVAILABLE"]
    Permit -->|Yes| BCrypt["Synchronous BCrypt at cost 12"]
    BCrypt --> Release["Release permit in finally"]
    Release -->|Hash returned| Save["Persist user"]
    Release -->|Verification returned| Valid{"Valid credentials?"}
    Release -->|Delegate threw| Failure["Propagate original failure"]
    Valid -->|Yes| JWT["Issue JWT"]
    Valid -->|No| Invalid["401 INVALID_CREDENTIALS"]
    CryptoBody -->|Accepted| CryptoDTO["MVC binding and encoded field validation"]
    CryptoDTO -->|Valid| Decode["CryptoController calls CryptoInputDecoder"]
    Decode -->|Invalid| Bad["400 INVALID_CRYPTO_INPUT"]
    Decode -->|Valid| Service["CryptoService"]
    Service --> Cipher["JCA AES-GCM"]
    Cipher -->|Success| History["Persist operation metadata"]
    Owner -->|Budget exhausted| Rate
    Owner -->|Admitted| JobBody["Job query and media checks<br/>4096-byte submission limit"]
    JobBody -->|Too large| JobLarge["413 JOB_REQUEST_TOO_LARGE"]
    JobBody -->|Accepted| Parser["JobController calls MatrixJobRequestParser"]
    Parser -->|Valid| Registry["JobService reserves registry capacity and owner quota"]
    Registry -->|Reserved| Executor["BoundedJobExecutor"]
    Executor -->|Rejected| Rollback["Roll back reservation"]
    Executor -->|Admitted| Worker["MatrixJobProcessor"]
    Security -.-> DB["Shared database infrastructure"]
    Auth -.-> DB
    Save -.-> DB
    History -.-> DB
```

Registration and login share the [password budget](#step-64-password-work-admission).
Only requests that reach password work can consume a permit. An oversized
body still returns 413 when the budget is full. A valid request that needs
an unavailable slot returns 503. The controller decodes Crypto fields after
Bean Validation and before service entry. A valid encoded length can hide
an extra decoded byte, so both checks remain necessary.

Auth and Crypto traffic bypasses both [Job rate budgets](ASYNC_JOBS.md#84-global-and-per-user-rate-limits)
and creates no Job reservations. An oversized Job can consume global and
owner admission before its 413 response, without reserving a registry entry
or submitting work. Job media failures keep `JOB_UNSUPPORTED_MEDIA_TYPE`.
Listing and cancellation still require empty bodies. Quotas, cancellation,
deadlines, retention and shutdown follow the [Job lifecycle](ASYNC_JOBS.md#6-job-lifecycle).

#### Failure precedence and recovery

With valid framing and compatible media, complete oversized malformed JSON
fails with 413 before Jackson. Under-limit unreadable JSON returns 400.
An I/O failure propagates, and a short read against a declared length raises
`EOFException`. Neither path dispatches the partial body to MVC. In the
[embedded HTTP tests](TESTING.md#request-size-and-workload-verification),
four truncated fixed-length requests produced `ClientAbortException` and
HTTP 400. Later valid requests succeeded. A container or a broken connection
can prevent delivery of any application JSON response.

#### Concurrent request isolation

[JsonRequestHttpIntegrationTest](../src/test/java/io/github/bagpiper1458/cryptoflow/controller/JsonRequestHttpIntegrationTest.java)
coordinated accepted and oversized requests for different identities.
Responses and persisted operations stayed with their owners. Size rejection
skipped password work, user creation, token issuance and cipher execution.
The test also checked recovery and used real Job submissions as controls
for rate, registry and executor observations.

#### Resource and transport limitations

The probe bounds application body reads per request. HTTP framing and total
network traffic fall outside that count. Servlet buffers, temporary arrays,
Jackson objects, decoded inputs and overlapping calls add memory use.
There is no fixed peak heap guarantee. CPU scheduling, heap, request threads
and JDBC connections remain shared. Slow clients, connection limits and
aggregate traffic require separate deployment controls.

## 2. Verification scope

The eight classes below are the original Step 6.1 suite. The later
[Job suites](TESTING.md#asynchronous-job-suites),
[resource management suites](TESTING.md#resource-management-suites) and
[request-size suites](TESTING.md#request-size-and-workload-suites)
have separate inventories.

| Test class | Cases | Focus |
|---|---:|---|
| [`UserRegistrationConcurrencyIntegrationTest`](../src/test/java/io/github/bagpiper1458/cryptoflow/controller/UserRegistrationConcurrencyIntegrationTest.java) | 5 | Registration and username uniqueness |
| [`AesGcmCipherConcurrencyTest`](../src/test/java/io/github/bagpiper1458/cryptoflow/crypto/gcm/AesGcmCipherConcurrencyTest.java) | 6 | Application AES-GCM |
| [`ExperimentalAes128ConcurrencyTest`](../src/test/java/io/github/bagpiper1458/cryptoflow/crypto/aes/ExperimentalAes128ConcurrencyTest.java) | 10 | Experimental block cipher |
| [`MatrixMultiplierConcurrencyTest`](../src/test/java/io/github/bagpiper1458/cryptoflow/crypto/matrix/MatrixMultiplierConcurrencyTest.java) | 32 | Prepared matrix evaluation |
| [`CryptoConcurrencyIntegrationTest`](../src/test/java/io/github/bagpiper1458/cryptoflow/controller/CryptoConcurrencyIntegrationTest.java) | 6 | API results and persistence |
| [`AuthenticationConcurrencyIntegrationTest`](../src/test/java/io/github/bagpiper1458/cryptoflow/security/AuthenticationConcurrencyIntegrationTest.java) | 5 | Principal and thread isolation |
| [`UserQueryConcurrencyIntegrationTest`](../src/test/java/io/github/bagpiper1458/cryptoflow/controller/UserQueryConcurrencyIntegrationTest.java) | 5 | Statistics and paginated history |
| [`TransactionRollbackConcurrencyIntegrationTest`](../src/test/java/io/github/bagpiper1458/cryptoflow/controller/TransactionRollbackConcurrencyIntegrationTest.java) | 4 | Commit, rollback and recovery |
| **Total** | **73** | **Eight classes** |

The 48 core cases use Java objects directly. The other 25 cases exercise
Spring Boot with MockMvc, the security filter chain, Spring Data JPA,
Flyway and MariaDB 11.4 Testcontainers. Protected requests use signed
JWTs and the application decoder. The tests coordinate selected calls
without replacing database queries, inserts or transaction management.

## 3. Cryptographic core thread-safety audit

The audit traced which objects survive a call and which belong to one
operation. Callers must keep input arrays stable while a call reads them.

| Component | Shared state and ownership |
|---|---|
| [AesGcmCipher](../src/main/java/io/github/bagpiper1458/cryptoflow/crypto/gcm/AesGcmCipher.java) | The application shares one `SecureRandom` per wrapper. Each invocation obtains and initializes its own JCA `Cipher`, processes the request and calls `doFinal`. Nonce and payload buffers belong to that operation. |
| `ExperimentalAes128`, `AesState` | Each block operation creates a mutable state object. Concurrent calls reuse the cipher instance without sharing that state. |
| `AesKeySchedule`, `AesSBox`, `MixColumns` | The schedule owns its expanded array and returns copies of round keys. Lookup tables remain private. MixColumns reuses prepared forward and inverse matrices. |
| `GaloisField`, `MatrixValidation` | Arithmetic and validation use call arguments and local values. |
| `MatrixMultiplier`, `PreparedMatrix` | The naive implementation copies coefficients. The dynamic implementation builds a private tree and allocates scratch space per evaluation. Both return separate result arrays. |

The REST APIs use JCA AES-128-GCM. Experimental AES-128 and the matrix
strategies serve algorithm tests and benchmarks. The reuse findings
apply to the two implementations reviewed here. A future implementation
of either matrix interface needs its own ownership review.

## 4. Backend shared-state audit

Spring singleton scope makes reuse possible. The audit checked whether
the controllers, services and authentication components retained mutable
request data across calls. They keep dependencies while request builders,
decoded inputs, identities and newly created entities belong to individual
calls. Spring Security resolves the authenticated principal for each
protected request. Controllers derive ownership from that principal.

The [job registry](ASYNC_JOBS.md#7-thread-safety-and-atomic-admission)
coordinates mutable state in a single JVM independently of these requests.
The password limiter shares a permit count across requests. It keeps
no per-user or per-IP state.
The JSON filter stores no body or stream cursor across calls.

[CryptoService](../src/main/java/io/github/bagpiper1458/cryptoflow/service/CryptoService.java) records an operation
only after successful encryption or decryption. On the normal request
path, the repository's `save()` transaction owns the write. The controller
builds its successful response after the service returns. A database commit
and HTTP delivery remain separate events. Retrying a request can create
another record.

[UserQueryService](../src/main/java/io/github/bagpiper1458/cryptoflow/service/UserQueryService.java) uses
`@Transactional(readOnly = true)`. Each statistics or history call has
its own read transaction. The read-only flag alone does not determine
isolation. The snapshot tests measure it on the reader's connection.

## 5. Concurrent registration and database uniqueness

An oversized registration stops before the service lookup or password work.
[AuthService](../src/main/java/io/github/bagpiper1458/cryptoflow/service/AuthService.java) normalizes usernames
with `Locale.ROOT`. An existence check can reject an existing account
early. The [database unique constraint](../src/main/resources/db/migration/V2__create_users.sql)
decides the outcome when two checks both report absence.
After a negative lookup, Step 6.4 requires a password permit for encoding.
The call releases its permit before `saveAndFlush` begins. The race below
describes two admitted registrations.

A test-only repository interceptor waits after each real negative check
for the target username. A two-party barrier lets both requests proceed
only once both checks have returned.

```text
Request A    exists = false ──┐             ┌── saveAndFlush
                              ├── barrier ──┤
Request B    exists = false ──┘             └── saveAndFlush
```

Both insert attempts reached the repository. One committed and returned
201. The other produced MariaDB error 1062, surfaced through
`DataIntegrityViolationException`. After the failed `saveAndFlush`
transaction rolled back, the service checked the username again.
Finding the committed account led to HTTP 409 with
`USERNAME_ALREADY_EXISTS`. If that check finds no match, the service
rethrows the original exception.

Either request can win. The suite also covers
four-way duplicates, case variants, distinct accounts and verification
of the winning credentials. A JVM lock would only coordinate callers
in one process. The database already enforces uniqueness.

## 6. Cryptographic core concurrency tests

- **AES-GCM (6).** Eight workers share a cipher wrapper. Round trips,
  different inputs, mixed encryption and decryption, authentication
  failures and shared read-only inputs are checked against independent
  JCA operations where applicable. The nonce check observed 128 distinct
  samples under one key (8 workers × 16 iterations). Sampling cannot
  guarantee future uniqueness.
- **Experimental AES-128 (10).** Five cases run with each multiplier.
  Workers share one cipher per case. Independent JCA
  `AES/ECB/NoPadding` results are prepared before dispatch solely as a
  single-block reference. The encryption, decryption and mixed cases
  each assign 16 blocks per worker. Two other cases check shared inputs
  and returned-array independence.
- **Matrices (32).** Two cases cover two strategies, Toeplitz and circulant
  matrices, and sizes 1, 4, 16 and 64. A separate polynomial multiplication
  reference supplies expected values. Workers prepare different matrices or
  share one prepared matrix. Each reuse worker runs eight rounds with
  its own vector and a shared vector, then retains one more shared-vector
  result. Changing coefficients after preparation and mutating one result
  after execution must leave other results intact.

These checks support reusing immutable data while keeping mutable work
buffers local. Serializing all calls would restrict independent work
without addressing a demonstrated shared-state defect.

## 7. Concurrent API persistence

Step 6.5 verified that rejected bodies and invalid decoded workloads add
no operation metadata. The following table preserves the earlier concurrency cases.

Each pair below gives the expected new ENCRYPT and DECRYPT rows for
one user. Decryption fixtures use the cipher directly, so creating a
payload adds no history entry.

| Case | New rows per user (ENCRYPT / DECRYPT) | Additional check |
|---|---|---|
| Encryption | 16 / 0 | Decrypt each returned payload |
| Decryption | 0 / 16 | Match each original input |
| Mixed operations | 9 / 7 | Preserve the requested operation type |
| Three users | 6 / 1, 2 / 6, 3 / 2 | Check each owner's records |
| Mixed outcomes | 5 / 4 | Seven rejected requests add no rows |
| Record integrity | 9 / 3, 2 / 8, 6 / 4 | Preserve an existing DECRYPT row |

A request-local observer captures generated IDs from the real repository
return value. The tests match each successful request to one row, then
compare the database change with the expected IDs, owners, operation types
and timestamps. Rejected requests must add no rows. The tests check results
against the submitted inputs without assuming contiguous IDs or completion
order.

## 8. Authentication isolation and thread reuse

These Step 6.1 tests check principal isolation and thread reuse. The
[password budget](#step-64-password-work-admission) limits concurrent
hashing independently of the identity in the security context.
The [JSON gate](#bounded-json-request-processing) runs before password
admission and preserves the earlier bearer authentication checks.

Four concurrent logins exercise BCrypt and JWT generation. The tests
decode the signed responses, check identity claims and call
`GET /api/v1/users/me`. A second case uses histories with 4/1, 1/3 and
2/1 encryptions/decryptions to check profile, history and statistics
ownership. Login-issued tokens also drive nine concurrent operations
across three users (3/1, 1/2 and 2/0).

Each of four workers executes this synchronous sequence on one thread.

```text
valid A (200) → missing (401) → valid B (200) → invalid (401) → valid A (200)
```

The test checks `SecurityContextHolder` immediately after each request
without clearing authentication first. The mixed batch starts a valid
login, a wrong password, a valid protected request and an unauthenticated
request together. Across 12 requests, four succeed and eight return 401
with `INVALID_CREDENTIALS` or `UNAUTHORIZED`. The expired token is ten
minutes past expiry, beyond the default 60-second clock skew. The
tampering case changes the decoded signature bytes.
Unauthorized crypto calls must leave the operation history unchanged.

## 9. Transaction isolation and snapshot consistency

The mixed read/write cases pair one reader with one writer per user.
Three pairs synchronize at repository entry for each round. The reader
can observe the state before or after that round's write. The tests
compare the response against the possible states for that user, then
verify exact counts and complete histories after all writes finish.
The three users start with 8/1, 1/9 and 4/4 encryptions/decryptions
and finish with 11/2, 2/12 and 6/5, respectively (27 rows growing to 38).

Two additional tests control the commit point. The reader checks the
active Spring transaction, its Hibernate session, JDBC isolation and
`@@SESSION.transaction_isolation` on the same connection. Both tests
observed **REPEATABLE READ**. The tests also recognize READ COMMITTED
and adjust the expected second read accordingly. They never change the
isolation level. The writer uses a separate connection and a new
`TransactionTemplate` transaction to commit two rows together.
The reader proceeds only after `afterCommit()` and a successful return
from the template. Exceptional completion fails the test.

### Statistics

The service counts ENCRYPT first, then DECRYPT, and adds the results.
Correct arithmetic alone cannot establish that both counts saw the same
snapshot. A repository interceptor pauses the reader after the first count.

```text
Reader   ENCRYPT = 4 ─────────────── wait ─────────────── DECRYPT = 2 → total 6
Writer                insert one of each type → commit
New read                                                               total 8
```

The next request saw five encryptions and three decryptions.

### History content and count

Spring Data can infer the total from a partial first page or a nonempty
partial later page. The test starts with 12 rows and requests page 0
with size 5. A full page exercises the count path. Both queries occur
inside one repository method, so observing only its return cannot locate
the commit between them.

A test-scoped Hibernate `StatementInspector` identifies target SQL and
returns it unchanged. A `SessionEventListener` correlates each classification
with JDBC execution start and end events on the selected reader session.
The callbacks check the bound transaction resource without issuing SQL.
The count waits before preparation until the independent writer commits.

```text
content start → content end → writer committed → count start → count end
    5 original rows           +2 rows                          total 12
```

The returned page matched the original five rows. A fresh traversal found
all 14 records. Both experiments agree with InnoDB consistent reads under
REPEATABLE READ. A different isolation level can change what a later
statement sees. The service does not promise a shared snapshot across
requests. These results gave no reason to override the isolation level.

### Password processing and transaction boundaries

[DatabaseResourceLifecycleIntegrationTest](../src/test/java/io/github/bagpiper1458/cryptoflow/controller/DatabaseResourceLifecycleIntegrationTest.java)
uses MockMvc without an enclosing test transaction. After the username
lookup, probes inside the controlled registration and login delegates
observed no active Spring transaction or synchronization and no thread-bound
DataSource or EntityManagerFactory resource. HikariCP reported zero active
connections and zero waiters at the quiescent baseline and during the
controlled pause. Pool-wide counts alone cannot identify which request
owns a connection.

With one password permit, the test paused registration inside the real
`saveAndFlush` transaction. The writer had bound resources and the pool
reported one active connection. A login completed before the write resumed,
demonstrating that persistence did not hold the password permit.

## 10. History ordering and pagination drift

The [repository](../src/main/java/io/github/bagpiper1458/cryptoflow/repository/CryptoOperationRepository.java)
orders each user's operations by `createdAt DESC, id DESC`. Seven fixtures
share one timestamp to exercise the ID tie-breaker. With no writes, a
page size of three yields all seven IDs exactly once.

The example uses ranks to show the observed shift. Actual IDs can have gaps.

| Request or action | Relative IDs |
|---|---|
| Read page 0 | 7, 6, 5 |
| Insert a newer row | 8 |
| Read page 1 at offset 3 | 5, 4, 3 |

The shared boundary row follows from offset pagination across independent
requests. Each response still contains unique IDs. Once writes stop, a
new traversal must return all eight records in order, with the correct
owner, operation type, UTC timestamp and page metadata.

[Job pages](ASYNC_JOBS.md#56-list-owned-jobs) have similar offset drift
across calls, with different ordering and storage. The in-memory collection
uses `submittedAt DESC` and canonical UUID text descending. State changes
can move rows into or out of a filter, and expiry can remove them. MariaDB
transaction isolation applies to operation history only in this comparison.

## 11. Transaction rollback isolation

The rollback suite locates the transaction interceptor on the live
repository proxy and checks the transaction attributes for `save()`.
In the observed chain, the transaction advice was at index 2. The test
inserted its advice immediately inside it at index 3, before repository
dispatch. An outer observer could see a return after commit, too late
to trigger rollback.

1. Check the new writable transaction and joined Hibernate session before
   and after the real save. Read the generated row by ID on the same
   JDBC connection, checking the connection ID, active database transaction,
   owner and type. No extra flush was required on the API path.
2. For a selected request, throw the test's own persistence exception
   before commit. Verify that MockMvc resolved that exact instance and
   returned HTTP 500 with `CRYPTO_OPERATION_FAILED` and `Cache-Control: no-store`.
3. Require one `afterCompletion(STATUS_ROLLED_BACK)` and no `afterCommit()`.
   Verify in a fresh transaction that the generated ID is absent and the
   baseline is unchanged. Successful writes must report `STATUS_COMMITTED`
   and one commit callback each.

In the overlapping cases the failing writer holds its transaction open
while independent connections perform the checks below.

```text
Writer    verify INSERT ───────── wait ───────── inject failure → rollback
Peers                    commit and read rows
Verifier                                                        fresh read
```

| Case | Evidence |
|---|---|
| Single rollback | The original two rows survived. The new ID was absent. |
| Same user | Three independent requests committed while the failed write was open. A fresh transaction saw six rows both before and after rollback. |
| Visibility | Readers started after the verified insert. Two statistics counts and one history call per user excluded the pending row. The second user's successful write remained visible. |
| Thread reuse | After rollback the same worker encrypted for another user and decrypted for the original user. Both identities and final records matched. |

The recovery checks examine transaction activity, synchronization, bound
JPA and JDBC resources and authentication without manually clearing them.
The test restores every original advisor by identity and position in a
`finally` block.

### Isolated connection pool exhaustion and recovery

The dedicated context used **test-only** HikariCP settings of
`maximum-pool-size=2`, `minimum-idle=2` and `connection-timeout=1000` (ms). With both connections borrowed, a third acquisition timed out and
login returned a safe `500 AUTH_OPERATION_FAILED`. After both loans were
returned, a fresh connection validated, login succeeded and the pool
returned to baseline. The test also checked pool closure on context teardown.

## 12. Combined regression results

The Step 6.1.6.4 combined run passed 73/73 in one Maven invocation.
Step 6.1.7 then ran all 324 backend cases in each of the benchmark and
standard builds. The standard run included all eight classes above and
passed both JaCoCo gates. The reports showed no unexpected skips, worker
timeouts, residual advice affecting other tests or fixture contamination.
These observations apply to the executed suite order and Spring contexts.

See the [dated results](TESTING.md#phase-61-local-verification) and
[coverage counters](TESTING.md#phase-61-jacoco-results) for the full
breakdown and the distinction between local runs and project inventory.

[Step 6.3.7](TESTING.md#phase-63-local-verification) retained the original
73 cases in the 658-test backend run. The 346 job-related cases also belong
to that backend inventory.

[Step 6.4.6](TESTING.md#phase-64-local-verification) passed the 26 resource
cases and the 347 cases selected by the Job command, including one new
authentication OpenAPI case. Both sets also ran in the 685-case backend suite.

[Step 6.5.6](TESTING.md#phase-65-local-verification) covered 113 request-size,
26 resource and 352 asynchronous cases. The 22 shared OpenAPI cases bring
the distinct focused count to 469, all included in the 769-case backend run.

## 13. Test execution and reproducibility

Use JDK 21, the Maven Wrapper and Docker Engine. The
[focused and combined commands](TESTING.md#focused-and-combined-concurrency-runs)
run from the repository root. The worker settings below refer to the
eight Step 6.1 suites. Each manages its own worker pool without global JUnit
parallel execution or sleeps to order calls. For Step 6.4, use the
[resource selector](TESTING.md#resource-management-suites).
For Step 6.5, run the [request-size selector](TESTING.md#request-size-and-workload-suites)
to include both controlled streams and real HTTP/1.1 framing.
Bounded latches, barriers and completion signals establish the interleavings.

| Suite | Pool size | Coordination and wait limit | Execution timeout | Termination wait |
|---|---:|---|---|---:|
| Registration | 2 or 4 | Start barrier and optional two-party absence barrier, 30 s | 30 s per future | 30 s |
| Three crypto core classes | 8 | Eight-party start barrier, 10 s | 20 s per batch | 10 s |
| Crypto API | 8 | First eight requests, 10 s | 30 s per batch | 15 s |
| Authentication | 4 | First four requests, 10 s | 30 s per batch | 15 s |
| Statistics and history | 6 | Two-party barriers or future signals, 10 s | 30 s per batch | 15 s |
| Transaction rollback | 4 | Future signals, 10 s | 30 s per batch | 15 s |

The API suite caps the pool at the smaller of eight and the batch size.
The query suite uses six tasks for the paired workloads and two for each
snapshot test. The pagination drift check issues sequential requests.
The rollback suite submits one task for each single-thread scenario,
four for the same-user case and three for the visibility case.

`CyclicBarrier` synchronizes participants that can run together. A partial
final group never has to fill a barrier. The snapshot and rollback tests
use `CompletableFuture` for one-time signals, which can also propagate an
exception to a waiting peer. The registration suite bounds each
`Future.get` separately. The other seven use timed `invokeAll` with one
shared deadline and check every returned future. The timeouts bound waits
and do not set performance targets.

## 14. Security and database safety

- Treat buffered bodies as sensitive. Never log or persist request bytes,
  passwords, bearer tokens, keys, plaintext, ciphertext or AAD in diagnostics
  or operation history. Request scope does not guarantee secure erasure.
- Keep the small test pool and controllable encoder confined to isolated
  contexts. Release gates and borrowed connections even on failure. Close
  only test-owned contexts and executors.
- Keep job ownership at the authenticated boundary. Workers receive a ticket
  and immutable command. Job snapshots stay in memory and matrix verification
  creates no crypto operation records.
- Use the [MariaDB test configuration](../src/test/java/io/github/bagpiper1458/cryptoflow/config/MariaDbTestConfiguration.java).
  Each integration suite checks `SELECT DATABASE()` against `cryptoflow_test`
  before setup and cleanup. Never point these tests at a development database.
- Commit fixtures before workers start. Keep requests outside any shared
  test transaction. Shut down the executor and confirm termination before
  deleting fixtures.
- Registration cleanup targets a unique username prefix. Other integration
  suites delete dependent operations for tracked user IDs before those
  users. Test-only interceptors and active thread-local state are removed
  in `finally` blocks.
- Use generated test inputs and independent request builders. MockMvc
  printing is disabled. Keep authentication and cryptographic material
  out of diagnostics, documentation and operation history.

## 15. Known limitations and future work

- Phase 6.1 used MockMvc in process. Step 6.2 also exercised chunked HTTP
  and concurrent capacity recovery against embedded Tomcat. Those focused
  checks leave broader network loads and servlet scheduling unverified.
- Step 6.3 extended embedded Tomcat coverage to listing and cancellation
  with empty and chunked requests. Browser tests did not force dispatch
  timing to obtain a successful queued cancellation.
- Step 6.4 exercised controlled password saturation and connection exhaustion.
  These tests establish logical admission boundaries only. They give no
  physical isolation or production throughput and latency guarantees.
  Sustained stress, comprehensive abuse prevention and multi-instance
  coordination remain open.
- Step 6.5 covered selected HTTP/1.1 boundaries and interrupted uploads.
  [Bounded reads](#resource-and-transport-limitations) alone cannot prevent
  denial of service or predict throughput under sustained load.
- Injecting a persistence exception does not simulate a database outage,
  storage failure or ambiguous commit after a connection loss.
- Offset pagination can shift between requests. Clients that need a
  complete traversal should account for concurrent changes.
- Repository advisor order and Hibernate SQL generation can change with
  framework upgrades. Recheck the observation points when upgrading.
- [JMH smoke runs](TESTING.md#jmh-compatibility) check execution compatibility.
  The [archived study](../benchmarks/BENCHMARKS.md) remains the performance
  reference.
