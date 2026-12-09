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
A Spring Boot backend now exposes the initial HTTP API,
providing the foundation for future cryptographic services.

The project focuses on:

- Software engineering and extensible architecture.
- Cryptographic correctness and automated verification.
- Algorithm optimization and performance benchmarking.
- Backend API development and database integration.
- Scalability, reliability, and cloud-native deployment.

## Project Status

Under active development.

The core cryptographic modules and performance benchmarks
have been implemented and evaluated:

- GF(2^8) arithmetic.
- Structured matrix multiplication architecture.
- Recursive Dynamic Multiplication.
- Experimental AES-128 encryption and decryption.
- JCA-based AES-GCM authenticated encryption.
- JMH performance and memory allocation benchmarking.
- Fixed-matrix repeated evaluation and preparation amortization analysis.

Phase 3 (Backend Engineering) is in progress. Spring Boot
4.2.0, embedded Tomcat, and the first REST endpoint have been
integrated. The current baseline includes 137 passing JUnit
tests and 36 previously completed JMH benchmark configurations.
The next milestone is the cryptographic service layer and
encryption/decryption REST APIs.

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
- Spring-managed application context and component scanning.
- Executable application JAR with the `app` classifier.
- Versioned REST endpoint at `GET /api/v1/status`.
- Java record response DTO and Jackson JSON serialization.
- MockMvc tests for successful requests, unsupported HTTP methods,
  and unknown endpoints.
- Separate JMH benchmark packaging preserved.

The status endpoint is a basic application liveness response.
It does not verify database or cryptographic service health.
Encryption/decryption HTTP endpoints are not yet implemented.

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
HTTP Client
    |
    v
Embedded Tomcat / Spring MVC DispatcherServlet
    |
    v
StatusController (GET /api/v1/status)
    |
    v
StatusResponse (record DTO)
    |
    v
Jackson JSON serialization / HTTP response
```

The backend and cryptographic core share the existing Maven project.
The service layer will connect them in a subsequent milestone.
The cryptographic core remains independent of Spring-specific APIs.

### Engineering Principles

- Separation of concerns.
- Abstraction and encapsulation.
- SOLID principles.
- Strategy Pattern.
- Dependency Injection readiness.
- Immutability and defensive copying.
- Reusable API contracts.
- Test-driven development.
- Reproducible automated testing.

## Testing and Verification

The project emphasizes correctness, reproducibility,
and regression testing through automated verification.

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
- Spring Boot application-context and MockMvc integration testing.

### Verification Results

| Verification | Coverage |
|---|---|
| GF(2^8) multiplication | 65,536 input combinations |
| Randomized matrix comparisons | 960 comparisons |
| Matrix types | Toeplitz and circulant |
| Matrix dimensions | 1, 2, 4, 8, 16, 32, 64, 128 |
| AES MixColumns | Known-answer test vector |
| Randomized testing | Fixed random seeds |

### Current Test Results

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
| **Total** | **137** |

All 137 JUnit tests currently pass with zero failures,
zero errors, and zero skipped tests.

Additional verification includes:

- 65,536 exhaustive GF(2^8) multiplication comparisons.
- 960 randomized matrix differential comparisons.
- 512 AES encryption and decryption comparisons against JCA.
- All 11 AES-128 round keys verified against NIST test vectors.
- AES-GCM known-answer decryption verification.
- Nonce, ciphertext, and authentication tag tampering detection.
- Incorrect key and AAD rejection.

The status endpoint is verified with MockMvc and manual HTTP
requests. Dedicated concurrency testing, database integration
testing, and application-level load testing remain future work.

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

- [Benchmark Report](benchmarks/BENCHMARKS.md)
- [Raw Matrix Results (JSON)](benchmarks/results/matrix-results.json)
- [Raw AES Results (JSON)](benchmarks/results/aes-results.json)

See [Run Performance Benchmarks](#run-performance-benchmarks)
for reproduction commands.

## Current Tech Stack

| Category | Technology |
|---|---|
| Programming Language | Java 21 |
| Build Tool | Maven |
| Build Reproducibility | Maven Wrapper |
| Backend | Spring Boot 4.2.0, Spring MVC |
| Web Server | Embedded Apache Tomcat |
| JSON Serialization | Jackson |
| Testing | JUnit Jupiter, Spring Boot Test, MockMvc |
| Performance Benchmarking | JMH 1.37 |
| Version Control | Git |
| Repository Hosting | GitHub |

## Planned Tech Stack

| Category | Technology |
|---|---|
| Frontend | React, TypeScript |
| Database | MariaDB |
| Database Migration | Flyway |
| Authentication and Authorization | Spring Security |
| Service Unit Testing | Mockito |
| Integration Testing | Testcontainers |
| Code Coverage | JaCoCo |
| Build Tool | Maven |
| CI/CD | GitHub Actions |
| Containerization | Docker |
| Reverse Proxy | Nginx |
| Container Orchestration | Kubernetes |
| Kubernetes Package Management | Helm |
| GitOps | ArgoCD |
| Service Mesh (Optional) | Istio |
| Metrics and Monitoring | Prometheus, Grafana |

## Project Structure

```text
cryptoflow/
├── .mvn/
├── src/
│   ├── main/
│   │   └── java/
│   │       └── io/github/bagpiper1458/cryptoflow/
│   │           ├── CryptoFlowApplication.java
│   │           ├── Main.java
│   │           ├── controller/
│   │           │   └── StatusController.java
│   │           ├── dto/
│   │           │   └── StatusResponse.java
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
│   │   └── java/
│   │       └── io/github/bagpiper1458/cryptoflow/
│   │           ├── MainTest.java
│   │           ├── controller/
│   │           │   └── StatusControllerTest.java
│   │           └── crypto/
│   │               ├── GaloisFieldTest.java
│   │               ├── matrix/
│   │               │   ├── MatrixMultiplierContractTest.java
│   │               │   ├── NaiveMatrixMultiplierTest.java
│   │               │   ├── DynamicMatrixMultiplierTest.java
│   │               │   └── MatrixMultiplierDifferentialTest.java
│   │               ├── aes/
│   │               │   ├── MixColumnsTest.java
│   │               │   ├── AesStateTest.java
│   │               │   ├── AesKeyScheduleTest.java
│   │               │   └── ExperimentalAes128Test.java
│   │               └── gcm/
│   │                   └── AesGcmCipherTest.java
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
- [ ] Cryptographic service layer
- [ ] Encryption and decryption REST APIs
- [ ] Layered architecture
- [ ] Dependency Injection
- [ ] Request validation
- [ ] Global exception handling
- [ ] API documentation with OpenAPI
- [ ] MariaDB integration
- [ ] Database schema design
- [ ] Database migration with Flyway
- [ ] Authentication and authorization with Spring Security

### Phase 4 — Frontend Development

- [ ] React and TypeScript project initialization
- [ ] Encryption and decryption interface
- [ ] Algorithm benchmarking dashboard
- [ ] Backend API integration
- [ ] Authentication interface
- [ ] Error handling and loading states

### Phase 5 — Testing Infrastructure and CI/CD

- [ ] Backend unit testing with JUnit and Mockito
- [ ] Integration testing with Testcontainers
- [ ] Code coverage reporting with JaCoCo
- [ ] GitHub Actions CI pipeline
- [ ] Automated build and test verification
- [ ] Continuous delivery pipeline

### Phase 6 — Concurrency and System Design

- [ ] Concurrency and thread-safety testing
- [ ] Asynchronous job processing
- [ ] Job status management
- [ ] Resource management
- [ ] Request size and workload limits
- [ ] Performance and load testing
- [ ] Scalability and reliability improvements

### Phase 7 — Cloud-native Deployment

- [ ] Docker containerization
- [ ] Docker Compose development environment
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

Maven does not need to be installed separately because
the project includes Maven Wrapper.

### Clone the Repository

```bash
git clone https://github.com/bagpiper1458/cryptoflow.git
cd cryptoflow
```

### Build and Test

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

### Run the Spring Boot Application

After a successful regular build, run the executable application JAR:

```bash
java -jar target/cryptoflow-0.1.0-SNAPSHOT-app.jar
```

The embedded HTTP server starts on port 8080 by default.
Keep this terminal running and open a second terminal for requests.

Alternatively, start the application through Maven:

Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run
```

Linux / macOS:

```bash
./mvnw spring-boot:run
```

### REST API

Base URL: `http://localhost:8080`

| Method | Path | Description | Success Status |
|---|---|---|---|
| GET | `/api/v1/status` | Basic application status | 200 OK |

Windows (PowerShell):

```powershell
curl.exe -i http://localhost:8080/api/v1/status
```

Linux / macOS:

```bash
curl -i http://localhost:8080/api/v1/status
```

Expected response: HTTP 200 with `Content-Type: application/json`.

```json
{
  "application": "CryptoFlow",
  "status": "UP"
}
```

A POST request to this endpoint returns HTTP 405. An unknown
endpoint returns HTTP 404. These behaviors are covered by the
three status controller integration tests.

The response is a basic liveness indicator, not a comprehensive
health or readiness check. For local-only development, add
`--server.address=127.0.0.1` when launching the application JAR.
Authentication and production security controls are not yet implemented.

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
The archived performance results predate Spring Boot integration;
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

Smoke measurements validate the benchmark execution path and
should not be used as final performance results.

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
production-ready security system.

Production deployment requires additional safeguards,
including:

- Secure key generation, storage, and rotation.
- Per-key encryption limits.
- Nonce lifecycle and collision risk management.
- Input size limits and resource protection.
- Secure transport and access control.
- Security auditing and operational monitoring.

Do not use this project to protect sensitive information
until the necessary security controls have been implemented
and reviewed.
