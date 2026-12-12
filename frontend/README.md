# CryptoFlow Frontend

The web interface for the CryptoFlow cryptographic processing and benchmarking platform.

## Tech Stack

- React 19
- TypeScript 6
- Vite 8
- ESLint 10
- Node.js 26
- npm 11

## Getting Started

Install dependencies:

```bash
npm ci
```

Start the local development server:

```bash
npm run dev -- --host 127.0.0.1
```

Open http://127.0.0.1:5173/ in a browser.

## Build and Verification

```bash
npm run build
npm run lint
```

The production build is generated in the `dist/` directory.

On Windows PowerShell, `npm.cmd` can be used instead of `npm`.

## Development Status

- [x] React and TypeScript initialization
- [x] Vite build configuration
- [x] ESLint configuration
- [x] Initial application page
- [ ] Application routing
- [ ] Backend API integration
- [ ] JWT authentication
- [ ] User dashboard
- [ ] Encryption and decryption interface
- [ ] Operation history and pagination
- [ ] Performance benchmark dashboard
- [ ] Frontend automated testing

See the [main project documentation](../README.md) for backend architecture, API documentation, and cryptographic benchmark results.