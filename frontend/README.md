# CryptoFlow Frontend

The web interface for the CryptoFlow cryptographic processing and benchmarking platform.

## Tech Stack

| Technology | Version |
|---|---|
| Node.js | 26.15.0 |
| npm | 11.21.3 |
| React / React DOM | 19.3.1 |
| TypeScript | 6.0.3 |
| Vite | 8.4.2 |
| React Router | 8.5.4 |
| Tailwind CSS / Vite plugin | 4.3.5 |
| Lucide React | 1.91.0 |
| ESLint | 10.17.0 |
| Axios | Locked in `package-lock.json` |

Versions reflect the locally reported environment. Dependencies are locked in `package-lock.json`.

## Getting Started

From `frontend/`, install the locked dependencies and start the development server:

```bash
npm ci
npm run dev
```

Open http://127.0.0.1:5173/. The Vite server binds to loopback with strict port 5173.
On Windows PowerShell, use `npm.cmd` in place of `npm`.
The page shell renders independently, but live backend status requires Spring Boot and its configured MariaDB database. Start them from the repository root following the [main README](../README.md), and keep the backend running in a separate terminal.

## Project Structure

```text
src/
├── api/              # Axios client, error normalization, endpoint wrappers
│   ├── client.ts
│   ├── errors.ts
│   ├── statusApi.ts
│   ├── authApi.ts
│   ├── cryptoApi.ts
│   └── userApi.ts
├── types/            # API contracts
│   ├── api.ts
│   ├── auth.ts
│   ├── crypto.ts
│   └── user.ts
├── components/       # Reusable UI components
│   ├── AuthForm.tsx
│   ├── BackendStatus.tsx
│   ├── Breadcrumbs.tsx
│   ├── PagePlaceholder.tsx
│   ├── WorkspaceHeader.tsx
│   └── WorkspaceSidebar.tsx
├── contexts/         # In-memory authentication session
│   ├── AuthContext.ts
│   └── AuthProvider.tsx
├── hooks/
│   └── useAuth.ts
├── layouts/          # Public and authenticated page shells
│   ├── PublicLayout.tsx
│   └── WorkspaceLayout.tsx
├── pages/            # Route-specific page components
├── routes/
│   ├── AppRoutes.tsx
│   └── ProtectedRoute.tsx
├── App.tsx           # BrowserRouter and AuthProvider composition
├── index.css         # Tailwind CSS and design tokens
└── main.tsx          # React entry point
```

React Router uses declarative nested routes and `Outlet` to render pages inside the appropriate public or authenticated workspace layout.
Tailwind CSS is integrated through `@tailwindcss/vite`; design tokens are defined using `@theme` in `src/index.css`.
Lucide React supplies SVG icons.

## Routes

| Path | Page | Current status | Access |
|---|---|---|---|
| `/` | Home | Landing page with backend status | Public |
| `/login` | Login | Functional form | Public; authenticated redirect implemented |
| `/register` | Register | Functional form | Public; authenticated redirect implemented |
| `/dashboard` | Dashboard | Placeholder | Authenticated |
| `/encrypt` | Encryption | Placeholder | Authenticated |
| `/decrypt` | Decryption | Placeholder | Authenticated |
| `/history` | Operation History | Placeholder | Authenticated |
| `/benchmarks` | Performance Benchmarks | Placeholder | Public |
| `*` | Not Found | Client-side 404 page | Public |

Protected routes redirect unauthenticated users to login. Login and registration implement authenticated redirects to the dashboard (manual verification pending). The homepage requests the public backend status; backend authorization remains independent of frontend navigation.
Production hosting must support SPA history fallback for frontend routes while preserving backend API routing.

## Application Layout and Navigation

`PublicLayout` renders home, login, registration, benchmarks, and the not-found page. Its header exposes a dashboard link and logout when authenticated.

`ProtectedRoute` wraps `WorkspaceLayout`, which renders dashboard, encryption, decryption, and history. The workspace includes a sidebar with active-route highlighting, a header with user information and logout, route-aware breadcrumbs, and a shared footer. Benchmarks and Back to Home lead to public pages using in-app links; authentication remains in memory across layout changes.

The default Tailwind `lg` breakpoint (1024 CSS pixels) switches between top navigation on smaller screens and a left sidebar on desktop. Navigation is always visible, rather than using a hamburger menu. The workspace uses two navigation columns below the `sm` breakpoint, four columns from `sm` to below `lg`, and a single sidebar column at `lg` and above.

## Backend API Integration

The shared Axios instance uses `/api/v1`, a 10-second timeout, and an `Accept: application/json` header. Vite proxies `/api` to `http://127.0.0.1:8080`, preserving the path. Production hosting will require a separate reverse proxy configuration.

| Method | Endpoint (relative to `/api/v1`) | Wrapper | Access |
|---|---|---|---|
| GET | `/status` | `getStatus` | Public |
| POST | `/auth/register` | `register` | Public |
| POST | `/auth/login` | `login` | Public |
| GET | `/users/me` | `getProfile` | Bearer |
| POST | `/crypto/encrypt` | `encrypt` | Bearer |
| POST | `/crypto/decrypt` | `decrypt` | Bearer |
| GET | `/crypto/operations` | `getOperationHistory` | Bearer |
| GET | `/crypto/statistics` | `getOperationStatistics` | Bearer |

The five protected wrappers accept a token explicitly. The authentication provider manages the session and handles current-token 401 responses. Status, registration, login, and profile wrappers are connected to the UI. The remaining four wrappers await feature page integration. TypeScript types do not validate runtime response bodies. `normalizeApiError` normalizes backend JSON errors, HTTP failures, network failures and timeouts. Never log credentials, tokens or cryptographic inputs.

The homepage checks application liveness on mount and on manual retry, and aborts outstanding status requests during cleanup. It does not continuously poll or check database readiness.

## Authentication

- Registration and login forms with client-side validation and backend error feedback.
- React authentication context, provider, and `useAuth` hook.
- In-memory JWT session and user profile loaded through `GET /api/v1/users/me` after login.
- Protected routes for dashboard, encryption, decryption, and history; public home and benchmarks.
- Authentication-aware navigation, logout, and landing-page action.
- Session expiry timer with focus and visibility checks; Axios response interceptor clears a session only when HTTP 401 rejects its current bearer token.
- No access token or password persistence in local or session storage by the application.

Reloading the SPA requires signing in again. Logout clears only the frontend session; it does not revoke server-issued tokens. There is no refresh token flow. In-memory storage limits persistence but does not prevent XSS. Frontend route guards are a user-interface control; Spring Security independently enforces API authorization.

Registration requires a username of 3–64 ASCII letters, digits, or underscores,
a password of at least 15 Unicode code points and at most 72 UTF-8 bytes,
and matching confirmation. The frontend rejects null characters in registration
passwords. The backend remains authoritative for validation and credentials.
Sign-in retrieves the user profile before establishing a session and redirects
to the dashboard. The expiry deadline uses the login response `expiresIn`.

## Build and Verification

```bash
npm run build
npm run lint
```

The production build is generated in `dist/`. Both `node_modules/` and `dist/` are ignored by Git.

Nine route scenarios, including the not-found page, have passed reported manual browser checks. Tailwind CSS and Lucide icons render locally. Post-merge routing dependency installation, build and lint passed. Build and lint for the API integration changes were also reported successful. Automated frontend unit, integration, and browser end-to-end tests are not yet implemented.

### Manual integration acceptance checks

With Vite and Spring Boot running, use a separate PowerShell terminal:

```powershell
Invoke-RestMethod -Uri "http://127.0.0.1:5173/api/v1/status" -Method Get
```

Verify `CryptoFlow` / `UP`, the connected status in the browser, and HTTP 200 in DevTools Network. Stop Spring Boot only and click the refresh status button to verify the error state; restart Spring Boot and retry to verify recovery. A failed proxy request may return HTTP 500 rather than a network error. These checks should be confirmed before merging; the API wrappers alone do not establish end-to-end verification of all endpoints.

### Authentication verification

| Check | Reported result |
|---|---|
| Authentication manual checks | 18/19 passed; one pending |
| Unauthenticated access | 4/4 passed |
| Registration | 4/4 passed |
| Login and authenticated navigation | 4/5 passed |
| Logout and browser storage | 4/4 passed |
| Simulated session expiry and rejected-token HTTP 401 | 2/2 passed |
| Temporary test code removal and normal login | Reported successful |
| Subsequent layout production build and ESLint (includes authentication code) | Passed |

The outstanding check is redirecting authenticated users away from login and registration during in-app navigation; it is planned for automated frontend tests. Direct URL entry or reload resets the in-memory session and is not a valid way to test that redirect. The expiry check temporarily shortened the frontend session deadline; it did not wait for actual server-side JWT expiry. The HTTP 401 check used an intentionally invalid current session token against the real backend. Temporary test code was removed and normal login was reported successful.

With both services running, register a local test account, sign in, and use
in-app navigation. Check registration HTTP 201, duplicate registration HTTP 409,
invalid credentials HTTP 401, and login/profile HTTP 200 in DevTools Network.
Check logout, reload, and the absence of application credentials in Local Storage
and Session Storage. Do not share or log request bodies, passwords, or JWTs.

### Layout integration verification

| Check | Reported result |
|---|---|
| Public layout | 4/4 passed |
| Workspace layout | 6/6 passed |
| Authentication regression | 3/3 passed |
| Responsive design | 3/3 passed |
| Total manual layout checks | 16/16 passed |
| Production build | Passed (471 ms Vite build) |
| ESLint | Passed |

Verify public pages, authenticated sidebar navigation, active links, breadcrumbs, user name, and switching between public and workspace layouts without losing the session. Check logout, unauthenticated redirects, and reload behavior. With DevTools device emulation, check narrow, tablet, and desktop viewports around the layout breakpoint, including navigation and horizontal overflow. These manual checks are not a full physical-device or cross-browser test suite. Post-merge layout verification remains pending.

## Development Status

- [x] React and TypeScript initialization
- [x] Vite build configuration
- [x] ESLint configuration
- [x] Landing page
- [x] Frontend architecture and routing
- [x] Tailwind CSS design tokens and Lucide React icons
- [x] Shared layout, navigation, and not-found page
- [x] Backend API client, typed wrappers and Vite proxy
- [x] Backend status component and shared error normalization
- [ ] Final status and recovery acceptance checks
- [x] JWT authentication and protected routes
- [x] Registration, login, profile retrieval, and logout
- [x] Authentication-aware navigation and session expiry/401 handling
- [x] 18 manual authentication checks passed
- [ ] Authenticated login/register redirect test (automated verification planned)
- [x] Separate public and authenticated workspace layouts
- [x] Responsive sidebar navigation, workspace header, and breadcrumbs
- [x] Layout production build, ESLint, and 16 manual integration checks
- [ ] User dashboard
- [ ] Encryption and decryption interface
- [ ] Operation history and pagination
- [ ] Performance benchmark dashboard
- [ ] Frontend automated testing

See the [main project documentation](../README.md) for backend architecture, API documentation, and cryptographic benchmark results.
