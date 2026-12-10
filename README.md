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
A Spring Boot backend exposes versioned REST APIs for application status
and JCA-based authenticated encryption and decryption, with input
validation, dependency injection, and centralized error handling.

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

Phase 3 (Backend Engineering) is in progress. Spring Boot 4.2.0,
embedded Tomcat, the cryptographic service layer, and three REST
endpoints have been implemented. The current baseline includes
184 passing automated tests and 36 previously completed JMH
benchmark configurations. OpenAPI 3.1 documentation and interactive
Swagger UI have been integrated. The next planned milestone is MariaDB
persistence, followed by database migrations and access control.
The backend is intended for local development and testing only.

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
- Versioned REST endpoints for status, encryption, and decryption.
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
key management, authentication, TLS, and deployment safeguards remain
future work.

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
    +-- StatusController --> StatusResponse
    |
    +-- CryptoController
            |  request DTO / Jakarta Bean Validation
            |  CryptoInputDecoder / CryptoApiLimits
            v
        CryptoService (@Service)
            |  constructor injection
            v
        AesGcmCipher (registered by CryptoConfiguration)
            |
            v
        JCA AES/GCM/NoPadding

Handled crypto exceptions --> GlobalExceptionHandler --> ApiErrorResponse
Responses --> Jackson JSON serialization / HTTP response
```

The Spring-managed service delegates cryptographic operations to the
existing framework-independent core. Each operation creates its own
JCA Cipher; the service does not retain request-specific keys or data.
The singleton design is not a substitute for concurrency testing.
The decoder and its custom input exception do not depend on Spring Web.
Controller advice is scoped to CryptoController, not every HTTP error
in the application. Experimental AES-128 is not used by the REST APIs.

### API Documentation Architecture

```text
OpenApiConfiguration + Controller annotations + DTO annotations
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
Documentation annotations do not replace runtime validation.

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
- Web MVC slice testing with Mockito and interaction verification.
- API error mapping, binary round trips, and boundary validation.
- Generated OpenAPI contract checks and executable documentation examples.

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
| Crypto Service Tests | 5 |
| Crypto Configuration Integration Tests | 2 |
| Crypto Input Decoder Tests | 12 |
| Crypto Error Handling Integration Tests | 4 |
| Crypto Controller Integration Tests | 12 |
| Crypto Controller Mockito Tests | 4 |
| OpenAPI Documentation Tests | 8 |
| **Total** | **184** |

All 184 automated tests pass in the reported local test run.

Additional verification includes:

- 65,536 exhaustive GF(2^8) multiplication comparisons.
- 960 randomized matrix differential comparisons.
- 512 AES encryption and decryption comparisons against JCA.
- All 11 AES-128 round keys verified against NIST test vectors.
- AES-GCM known-answer decryption verification.
- Nonce, ciphertext, and authentication tag tampering detection.
- Incorrect key and AAD rejection.

The status and cryptographic endpoints are verified with MockMvc
and manual local HTTP requests. Crypto API tests cover text and
arbitrary binary data, empty and maximum-sized inputs, nonce
randomization, invalid keys, tampering, incorrect AAD, malformed
requests, both validation layers, and unsupported methods/media types.
Mockito slice tests verify decoded arguments, rejection before service
invocation, and generic HTTP 500 mapping for simulated security failures.
OpenAPI tests check metadata, operation summaries and tags, response
schema references, required fields, encoded length limits, Base64
content encoding, error codes, and examples. They also execute the
documented fixed decryption example and an encryption/decryption
round trip using the generated request examples. These tests do not
constitute full OpenAPI specification conformance testing or browser E2E testing.
MockMvc does not open a real TCP connection. Dedicated concurrency,
database integration, load testing, and security auditing remain future work.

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
| Request Validation | Jakarta Bean Validation, Hibernate Validator |
| API Documentation | Springdoc OpenAPI 3.2.1, OpenAPI 3.1, Swagger UI |
| Testing | JUnit Jupiter, Spring Boot Test, MockMvc, Mockito, JsonPath |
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
│   │           ├── config/
│   │           │   ├── CryptoConfiguration.java
│   │           │   └── OpenApiConfiguration.java
│   │           ├── controller/
│   │           │   ├── StatusController.java
│   │           │   └── CryptoController.java
│   │           ├── dto/
│   │           │   ├── StatusResponse.java
│   │           │   ├── crypto/
│   │           │   │   ├── EncryptRequest.java
│   │           │   │   ├── EncryptResponse.java
│   │           │   │   ├── DecryptRequest.java
│   │           │   │   └── DecryptResponse.java
│   │           │   └── error/
│   │           │       └── ApiErrorResponse.java
│   │           ├── exception/
│   │           │   ├── InvalidCryptoInputException.java
│   │           │   └── GlobalExceptionHandler.java
│   │           ├── service/
│   │           │   └── CryptoService.java
│   │           ├── validation/
│   │           │   ├── CryptoApiLimits.java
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
│   │   └── java/
│   │       └── io/github/bagpiper1458/cryptoflow/
│   │           ├── MainTest.java
│   │           ├── config/
│   │           │   └── CryptoConfigurationTest.java
│   │           ├── controller/
│   │           │   ├── StatusControllerTest.java
│   │           │   ├── CryptoErrorHandlingTest.java
│   │           │   ├── CryptoControllerIntegrationTest.java
│   │           │   ├── CryptoControllerMockTest.java
│   │           │   └── OpenApiDocumentationTest.java
│   │           ├── service/
│   │           │   └── CryptoServiceTest.java
│   │           ├── validation/
│   │           │   └── CryptoInputDecoderTest.java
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
java -jar target/cryptoflow-0.1.0-SNAPSHOT-app.jar --server.address=127.0.0.1
```

The embedded HTTP server starts on port 8080 by default. The command
above binds it to the loopback interface for local testing.
Keep this terminal running and open a second terminal for requests.

Alternatively, start the application through Maven:

Windows (PowerShell):

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.arguments=--server.address=127.0.0.1"
```

Linux / macOS:

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--server.address=127.0.0.1
```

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

Swagger UI groups endpoints into **Application Status** and
**Cryptographic Operations**. It documents request and response
schemas, Base64 encoding, validation constraints, and the handled
cryptographic HTTP 400 and 500 responses. Framework-level routing
errors are not exhaustively documented by the custom error contract.

#### Try encryption and decryption in Swagger UI

1. Expand `POST /api/v1/crypto/encrypt` and select **Try it out**.
2. Use the documented test request and select **Execute**.
3. Copy the returned `payloadBase64` value.
4. Expand `POST /api/v1/crypto/decrypt`, select **Try it out**,
   replace its `payloadBase64` with the value from step 3, and keep
   the same test key and AAD as in the encryption request.
5. Execute the request and verify that the response contains
   `plaintextBase64` equal to `SGVsbG8sIENyeXB0b0Zsb3ch`
   (UTF-8 text: `Hello, CryptoFlow!`).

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

| Method | Path | Description | Success Status |
|---|---|---|---|
| GET | `/api/v1/status` | Basic application status | 200 OK |
| POST | `/api/v1/crypto/encrypt` | AES-128-GCM authenticated encryption | 200 OK |
| POST | `/api/v1/crypto/decrypt` | AES-128-GCM authenticated decryption | 200 OK |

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

A POST request to this endpoint returns HTTP 405. An unknown
endpoint returns HTTP 404. These behaviors are covered by the
three status controller integration tests.

The response is a basic liveness indicator, not a comprehensive
health or readiness check.

#### Cryptographic API Contract

Both cryptographic endpoints consume and produce `application/json`.
All input fields are required strings using standard Base64 (the Java
basic decoder also accepts valid unpadded input). Empty plaintext and
AAD are supported. Base64 is an encoding, not a security mechanism.

| Field | Decoded length (bytes) | Maximum encoded characters |
|---|---:|---:|
| `keyBase64` | Exactly 16 | 24 |
| `plaintextBase64` | 0–65,536 | 87,384 |
| `payloadBase64` | 28–65,564 | 87,420 |
| `aadBase64` | 0–4,096 | 5,464 |

These are API limits, not inherent AES-GCM algorithm limits. DTO
validation checks null and encoded length; the decoder checks format
and decoded length. This does not enforce a total HTTP body-size limit.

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

#### Local Round-trip Example (Windows PowerShell)

Keep the loopback-bound application running in another terminal.
Use only synthetic data and the public test key shown below.

```powershell
$baseUrl = "http://127.0.0.1:8080/api/v1/crypto"
$key = "AAECAwQFBgcICQoLDA0ODw=="
$plaintext = "Hello, CryptoFlow!"
$encoded = [Convert]::ToBase64String([System.Text.Encoding]::UTF8.GetBytes($plaintext))
$body = @{ keyBase64 = $key; plaintextBase64 = $encoded; aadBase64 = "" } | ConvertTo-Json -Compress
$encrypted = Invoke-RestMethod -Uri "$baseUrl/encrypt" -Method Post -ContentType "application/json" -Body $body
$decryptBody = @{ keyBase64 = $key; payloadBase64 = $encrypted.payloadBase64; aadBase64 = "" } | ConvertTo-Json -Compress
$decrypted = Invoke-RestMethod -Uri "$baseUrl/decrypt" -Method Post -ContentType "application/json" -Body $decryptBody
$decoded = [System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($decrypted.plaintextBase64))
$decoded -ceq $plaintext
```

Expected output: `True`. The decoded encrypted payload is 46 bytes
for this 18-byte plaintext (including 28 bytes of AES-GCM overhead).

#### Error Responses

Handled cryptographic API failures use a consistent JSON object:

```json
{
  "code": "DECRYPTION_FAILED",
  "message": "Decryption authentication failed."
}
```

| HTTP status | Error code | Condition |
|---|---|---|
| 400 | `INVALID_CRYPTO_INPUT` | Invalid Base64 or decoded length |
| 400 | `VALIDATION_FAILED` | Required field or encoded length violation |
| 400 | `MALFORMED_REQUEST` | Unreadable request body |
| 400 | `DECRYPTION_FAILED` | Authentication failure |
| 500 | `CRYPTO_OPERATION_FAILED` | Other checked cryptographic failures |

These responses use fixed messages and `Cache-Control: no-store`.
They do not include rejected values or internal exception details.
Routing errors such as HTTP 404, 405, and 415 still use Spring's
standard handling rather than this crypto-specific contract.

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
production-ready security system. The local REST API receives raw
caller-supplied keys, plaintext, and AAD as Base64 strings. These are
sensitive values, not protected merely by Base64 encoding or redacted
DTO `toString()` methods. Do not log request or response bodies, and
do not expose the current service to untrusted networks. Interactive
API documentation is also intended for local development only; review
its access controls before any deployment.

Production deployment requires additional safeguards,
including:

- Secure key generation, storage, and rotation.
- Per-key encryption limits.
- Nonce lifecycle and collision risk management.
- Total request-body size limits, resource protection, and rate limiting.
- Secure transport (TLS) and authentication/authorization.
- Review of request, exception, and infrastructure logging for data leakage.
- Security auditing and operational monitoring.

Do not use this project to protect sensitive information
until the necessary security controls have been implemented
and reviewed.
