# CryptoFlow Agent Instructions

## 1. Project Overview

CryptoFlow is a full-stack cryptographic platform and
software engineering portfolio project.

The project combines authenticated encryption,
user-specific operation management, experimental
finite-field algorithms, and performance analysis.

Consult README.md, frontend/README.md, docs/TESTING.md,
and the relevant source files before making changes.

## 2. Technology Stack

- Backend: Java 21, Spring Boot, Maven Wrapper
- Frontend: React, TypeScript, Vite, Tailwind CSS
- Database: MariaDB, Spring Data JPA, Flyway
- Authentication: Spring Security, JWT
- Backend testing: JUnit, Mockito, Testcontainers
- Frontend testing: Vitest, React Testing Library, MSW
- End-to-end testing: Playwright
- Code coverage: JaCoCo, V8
- Benchmarking: JMH
- CI: GitHub Actions
- Local development environment: Windows and PowerShell

Verify actual dependency versions from the project files.

## 3. Development Workflow

For every development task:

1. Inspect the existing implementation and Git status.
2. Identify relevant files and dependencies.
3. Explain the findings and proposed implementation plan.
4. Wait for user approval before modifying files.
5. Implement the smallest complete solution.
6. Add or update appropriate tests.
7. Run relevant verification commands.
8. Review the final diff.
9. Report results, limitations, and remaining concerns.

Do not perform unrelated refactoring or expand the scope
without approval.

## 4. Git Workflow

- Follow the existing Issue and Pull Request workflow.
- Perform development on the designated feature branch.
- Do not modify the main branch directly.
- Preserve existing user changes.
- Do not create, switch, or delete branches without approval.
- Do not stage, commit, push, or merge without explicit
  user approval.
- Do not use destructive Git commands without approval.
- Suggest Conventional Commit messages when appropriate.
- Review git status and git diff before completion.
- Preserve branch protection and required CI checks.

## 5. Code Quality

- Follow existing project conventions and architecture.
- Prefer readable, maintainable, strongly typed code.
- Avoid unnecessary abstractions and dependencies.
- Preserve existing public APIs unless changes are approved.
- Do not suppress errors or warnings merely to pass checks.
- Do not weaken validation or exception handling.
- Do not disable tests or reduce coverage thresholds.
- Obtain approval before adding production dependencies.
- Keep source code, comments, and documentation in English.

## 6. Backend Development

- Preserve separation between controllers, services,
  repositories, DTOs, and cryptographic components.
- Maintain consistent API response and error formats.
- Preserve database transaction and user ownership semantics.
- Use Flyway for database schema changes.
- Do not modify migrations already applied to persistent
  environments; introduce new migrations when needed.
- Evaluate thread safety for shared Spring singleton beans.
- Prefer stateless or immutable designs.
- Do not introduce synchronization without justification.

## 7. Cryptography and Security

- Use the existing JCA-based AES-GCM implementation for
  application-level authenticated encryption.
- Keep experimental cryptographic algorithms independent
  from production-facing encryption.
- Preserve nonce uniqueness and authentication guarantees.
- Never introduce deterministic randomness into
  application-level cryptographic operations.
- Never log or persist encryption keys, plaintext,
  ciphertext, or associated authenticated data in
  operation-history records.
- Preserve JWT validation and user data isolation.
- Never expose passwords, JWT secrets, tokens, or
  database credentials.
- Do not read or print secret values from .env files.
- Do not commit environment files containing credentials.
- Use isolated test databases for destructive testing.
- Never delete or reset development database data
  without explicit approval.

## 8. Frontend Development

- Preserve existing React and TypeScript conventions.
- Maintain the separation of API clients, hooks,
  components, pages, and routes.
- Preserve protected routes and authentication behavior.
- Do not persist credentials or JWTs in browser storage.
- Preserve loading, success, error, and empty states.
- Maintain responsive design and accessibility.
- Preserve route-based lazy loading.
- Avoid unnecessary bundle size increases.

## 9. Testing and Verification

Use the Maven Wrapper for backend verification.

Backend full verification from the repository root:

    .\mvnw.cmd clean verify

Frontend verification from frontend/:

    npm.cmd run test:coverage
    npm.cmd run build
    npm.cmd run lint

For E2E verification, use the isolated environment
documented in docs/TESTING.md.

    npm.cmd run test:e2e

Run focused tests during implementation and the appropriate
regression tests before completion.

Do not claim tests passed unless they were actually executed
successfully.

Report environmental blockers, skipped checks, and
unverified behavior explicitly.

Preserve JaCoCo and Vitest coverage quality gates.

## 10. Performance Benchmarks

- Preserve existing benchmark compatibility.
- Keep benchmark code separate from application behavior.
- Do not present simulated data as measured results.
- Do not overwrite reference benchmark results without
  approval.
- Document benchmark methodology and reproducibility limits.
- Verify performance claims using appropriate measurements.

## 11. Documentation

Update relevant documentation when functionality,
configuration, architecture, or operational procedures change.

Maintain consistency between documentation and actual
implementation.

Do not report unfinished functionality as completed.

## 12. Communication

- Respond to the project owner in Traditional Chinese.
- Keep code and technical documentation in English.
- Explain significant design decisions and trade-offs.
- Prioritize practical implementation and verification.
- Identify uncertainties instead of guessing.

For each completed implementation, report:

1. Implementation summary
2. Files changed
3. Important design decisions
4. Test commands and actual results
5. Security or compatibility considerations
6. Remaining limitations
7. Suggested commit message

The project owner retains final authority over
implementation approval, Git operations, and releases.
