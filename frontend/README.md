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
│   ├── BackendStatus.tsx
│   └── PagePlaceholder.tsx
├── layouts/          # Shared navigation and page shell
│   └── AppLayout.tsx
├── pages/            # Route-specific page components
├── routes/
│   └── AppRoutes.tsx
├── App.tsx           # BrowserRouter and application composition
├── index.css         # Tailwind CSS and design tokens
└── main.tsx          # React entry point
```

React Router uses declarative nested routes and `Outlet` to render pages inside the shared layout.
Tailwind CSS is integrated through `@tailwindcss/vite`; design tokens are defined using `@theme` in `src/index.css`.
Lucide React supplies SVG icons.

## Routes

| Path | Page | Current status | Intended access |
|---|---|---|---|
| `/` | Home | Landing page with backend status | Public |
| `/login` | Login | Placeholder | Public |
| `/register` | Register | Placeholder | Public |
| `/dashboard` | Dashboard | Placeholder | Authenticated |
| `/encrypt` | Encryption | Placeholder | Authenticated |
| `/decrypt` | Decryption | Placeholder | Authenticated |
| `/history` | Operation History | Placeholder | Authenticated |
| `/benchmarks` | Performance Benchmarks | Placeholder | Public |
| `*` | Not Found | Client-side 404 page | Public |

All frontend routes are currently accessible without login. Authentication and protected route enforcement are planned. The homepage requests the public backend status; backend authorization remains independent of frontend navigation.
Production hosting must support SPA history fallback for frontend routes while preserving backend API routing.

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

The five protected wrappers accept a token explicitly. Authentication state, token lifecycle, and protected routes remain future work. The other wrappers are not yet connected to feature pages. TypeScript types do not validate runtime response bodies. `normalizeApiError` normalizes backend JSON errors, HTTP failures, network failures and timeouts. Never log credentials, tokens or cryptographic inputs.

The homepage checks application liveness on mount and on manual retry, and aborts outstanding status requests during cleanup. It does not continuously poll or check database readiness.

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
- [ ] JWT authentication and protected routes
- [ ] User dashboard
- [ ] Encryption and decryption interface
- [ ] Operation history and pagination
- [ ] Performance benchmark dashboard
- [ ] Frontend automated testing

See the [main project documentation](../README.md) for backend architecture, API documentation, and cryptographic benchmark results.
