# CryptoFlow

A cloud-native cryptographic processing and benchmarking platform.

## Overview

CryptoFlow aims to integrate a research-based dynamic matrix
multiplication algorithm over GF(2^8) into an experimental AES
implementation.

The project focuses on software engineering, cryptographic
correctness, performance optimization, scalability, and
cloud-native deployment.

## Project Status

Under active development.

## Implemented Features

### Structured Matrix-Vector Multiplication

- Common interfaces for interchangeable multiplication strategies.
- Support for Toeplitz and circulant matrices over GF(2^8).
- Separation of matrix preparation and evaluation.
- Naive O(N^2) multiplication with O(N) matrix storage.
- Immutable prepared matrices using defensive copying.
- Reusable contract tests for correctness, input validation,
  immutability, and result independence.

### GF(2^8) Arithmetic

- Field addition using bitwise XOR.
- Multiplication by x (xtime).
- General field multiplication using shift-and-XOR.
- AES irreducible polynomial (0x11B).
- Input validation and exception handling.
- JUnit parameterized tests.
- Exhaustive verification of all 65,536 multiplication
  input combinations against a reference implementation.

## Planned Tech Stack

- **Backend:** Java 21, Spring Boot
- **Frontend:** React, TypeScript
- **Database:** MariaDB, Flyway
- **Authentication:** Spring Security
- **Testing:** JUnit, Mockito, JaCoCo, Testcontainers
- **Benchmarking:** JMH
- **Build Tool:** Maven
- **CI/CD:** GitHub Actions
- **Containerization:** Docker
- **Reverse Proxy:** Nginx
- **Orchestration:** Kubernetes, Helm
- **GitOps:** ArgoCD
- **Service Mesh:** Istio
- **Monitoring:** Prometheus, Grafana

## Roadmap

- [x] Java development environment
- [x] Maven project initialization
- [x] JUnit testing infrastructure
- [x] Maven Wrapper
- [x] GF(2^8) arithmetic
- [x] Matrix multiplication architecture
- [x] Naive matrix multiplication baseline
- [ ] Dynamic Multiplication
- [ ] AES implementation and verification
- [ ] Performance benchmarking
- [ ] Spring Boot REST API
- [ ] MariaDB integration and database migration
- [ ] Authentication and authorization
- [ ] React frontend
- [ ] Unit and integration testing
- [ ] CI/CD pipeline
- [ ] Asynchronous job processing
- [ ] Docker containerization
- [ ] Kubernetes and Helm
- [ ] ArgoCD GitOps deployment
- [ ] Prometheus and Grafana monitoring
- [ ] Istio service mesh (optional)

## Prerequisites

- JDK 21
- Git

## Build and Test

### Windows

```powershell
.\mvnw.cmd clean verify
```

### Linux / macOS

```bash
./mvnw clean verify
```

## Related Research

- [Dynamic Matrix Multiplication](https://github.com/bagpiper1458/dynamic-matrix-multiplication)

## Security Notice

The experimental cryptographic implementation is intended for
research and educational purposes. It is not intended to
protect sensitive data in production environments.
