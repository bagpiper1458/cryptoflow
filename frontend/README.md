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

Versions reflect the locally reported environment. Dependencies are locked in `package-lock.json`.

## Getting Started

From `frontend/`, install the locked dependencies and start the development server:

```bash
npm ci
npm run dev -- --host 127.0.0.1
```

Open http://127.0.0.1:5173/ (or the URL reported by Vite).
On Windows PowerShell, use `npm.cmd` in place of `npm`.
The current frontend does not require Spring Boot or MariaDB to run.

## Project Structure

```text
src/
├── components/       # Reusable UI components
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
| `/` | Home | Landing page | Public |
| `/login` | Login | Placeholder | Public |
| `/register` | Register | Placeholder | Public |
| `/dashboard` | Dashboard | Placeholder | Authenticated |
| `/encrypt` | Encryption | Placeholder | Authenticated |
| `/decrypt` | Decryption | Placeholder | Authenticated |
| `/history` | Operation History | Placeholder | Authenticated |
| `/benchmarks` | Performance Benchmarks | Placeholder | Public |
| `*` | Not Found | Client-side 404 page | Public |

All frontend routes are currently accessible without login. Authentication and protected route enforcement are planned. The frontend does not yet request backend data, and backend authorization remains independent of frontend navigation.
Production hosting must support SPA history fallback for frontend routes while preserving backend API routing.

## Build and Verification

```bash
npm run build
npm run lint
```

The production build is generated in `dist/`. Both `node_modules/` and `dist/` are ignored by Git.

Nine route scenarios, including the not-found page, have passed reported manual browser checks. Tailwind CSS and Lucide icons render locally. Run the build and lint commands above before merging routing changes. Automated frontend unit, integration, and browser end-to-end tests are not yet implemented.

## Development Status

- [x] React and TypeScript initialization
- [x] Vite build configuration
- [x] ESLint configuration
- [x] Landing page
- [x] Frontend architecture and routing
- [x] Tailwind CSS design tokens and Lucide React icons
- [x] Shared layout, navigation, and not-found page
- [ ] Backend API integration
- [ ] JWT authentication and protected routes
- [ ] User dashboard
- [ ] Encryption and decryption interface
- [ ] Operation history and pagination
- [ ] Performance benchmark dashboard
- [ ] Frontend automated testing

See the [main project documentation](../README.md) for backend architecture, API documentation, and cryptographic benchmark results.
