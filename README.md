# CryptoFlow

A cloud-native cryptographic processing and benchmarking platform.

## Overview

CryptoFlow aims to integrate a research-based Dynamic Multiplication
algorithm over GF(2^8) into an experimental AES implementation.

The project focuses on:

- Software engineering and extensible architecture.
- Cryptographic correctness and automated verification.
- Algorithm optimization and performance benchmarking.
- Backend API development and database integration.
- Scalability, reliability, and cloud-native deployment.

## Project Status

Under active development.

The core finite-field arithmetic, structured matrix multiplication
architecture, recursive Dynamic Multiplication algorithm, and
experimental AES-128 implementation have been implemented
and verified.

The next milestones are JCA-based AES-GCM encryption,
performance benchmarking, and Spring Boot backend development.

The next milestone is AES implementation and integration.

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
- Recursive coefficient preparation using immutable trees.
- Immutable tree representation using Java records.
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

Theoretical reductions in finite-field multiplication counts
do not necessarily translate into runtime speedups.
Performance will be evaluated using JMH benchmarks.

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
| Application Smoke Test | 1 |
| **Total** | **122** |

All 122 JUnit tests currently pass with zero failures
and zero errors.

Additional verification includes:

- 65,536 exhaustive GF(2^8) multiplication comparisons.
- 960 randomized matrix differential comparisons.
- 512 AES encryption and decryption comparisons against JCA.
- All 11 AES-128 round keys verified against NIST test vectors.

Dedicated concurrency testing and runtime performance
benchmarking have not yet been implemented.

## Current Tech Stack

| Category | Technology |
|---|---|
| Programming Language | Java 21 |
| Build Tool | Maven |
| Build Reproducibility | Maven Wrapper |
| Testing | JUnit 5 |
| Version Control | Git |
| Repository Hosting | GitHub |

## Planned Tech Stack

| Category | Technology |
|---|---|
| Backend | Java 21, Spring Boot |
| Frontend | React, TypeScript |
| Database | MariaDB |
| Database Migration | Flyway |
| Authentication and Authorization | Spring Security |
| Unit Testing | JUnit, Mockito |
| Integration Testing | Testcontainers |
| Code Coverage | JaCoCo |
| Performance Benchmarking | JMH |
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
│   │           ├── Main.java
│   │           └── crypto/
│   │               ├── GaloisField.java
│   │               ├── matrix/
│   │               │   ├── MatrixMultiplier.java
│   │               │   ├── PreparedMatrix.java
│   │               │   ├── NaiveMatrixMultiplier.java
│   │               │   ├── DynamicMatrixMultiplier.java
│   │               │   └── MatrixValidation.java
│   │               └── aes/
│   │                   ├── AesSBox.java
│   │                   ├── AesState.java
│   │                   ├── AesKeySchedule.java
│   │                   ├── MixColumns.java
│   │                   └── ExperimentalAes128.java
│   └── test/
│       └── java/
│           └── io/github/bagpiper1458/cryptoflow/
│               ├── MainTest.java
│               └── crypto/
│                   ├── GaloisFieldTest.java
│                   ├── matrix/
│                   │   ├── MatrixMultiplierContractTest.java
│                   │   ├── NaiveMatrixMultiplierTest.java
│                   │   ├── DynamicMatrixMultiplierTest.java
│                   │   └── MatrixMultiplierDifferentialTest.java
│                   └── aes/
│                       ├── MixColumnsTest.java
│                       ├── AesStateTest.java
│                       ├── AesKeyScheduleTest.java
│                       └── ExperimentalAes128Test.java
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

### Phase 2 — Cryptographic Core

- [x] GF(2^8) arithmetic
- [x] Exhaustive finite-field multiplication verification
- [x] Matrix multiplication architecture
- [x] Naive matrix multiplication baseline
- [x] Recursive Dynamic Multiplication
- [x] Shared input validation
- [x] Core arithmetic and algorithm unit testing
- [x] Contract testing
- [x] Randomized differential testing
- [x] AES implementation and verification
- [x] AES MixColumns integration with interchangeable strategies
- [x] AES-128 key expansion
- [x] AES encryption and decryption
- [x] NIST known-answer testing
- [x] JCA differential testing
- [ ] Standard AES-GCM encryption and decryption using JCA
- [ ] JMH performance benchmarking

### Phase 3 — Backend Engineering

- [ ] Spring Boot project integration
- [ ] REST API design and implementation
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

### Run the Current Application

After successfully building the project:

```bash
java -cp target/cryptoflow-0.1.0-SNAPSHOT.jar io.github.bagpiper1458.cryptoflow.Main
```

Expected output:

```text
Hello, CryptoFlow!
```

The current entry point is a smoke-test application.
Backend services and user-facing functionality are still
under development.

## Related Research

CryptoFlow builds upon research on efficient structured
matrix-vector multiplication over GF(2^8).

- [Dynamic Matrix Multiplication](https://github.com/bagpiper1458/dynamic-matrix-multiplication)

The original research implementation is written in C++.
CryptoFlow integrates a Java implementation into an extensible
software architecture for cryptographic experiments,
automated verification, and performance benchmarking.

## Security Notice

The experimental cryptographic implementation is intended
for research, education, and performance benchmarking.

It has not undergone a comprehensive cryptographic security
audit or side-channel resistance evaluation. It must not be
used to protect sensitive data in production environments.

The planned production-oriented encryption service will use
standard Java Cryptography Architecture (JCA) implementations
with authenticated encryption (AES-GCM).

Experimental cryptographic implementations will remain
separate from production-oriented cryptographic operations.
