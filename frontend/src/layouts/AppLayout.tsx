import { ShieldCheck } from 'lucide-react'
import { Link, NavLink, Outlet } from 'react-router'

const navigation = [
  { label: 'Home', path: '/' },
  { label: 'Dashboard', path: '/dashboard' },
  { label: 'Encrypt', path: '/encrypt' },
  { label: 'Decrypt', path: '/decrypt' },
  { label: 'History', path: '/history' },
  { label: 'Benchmarks', path: '/benchmarks' },
]

export default function AppLayout() {
  return (
    <div className="flex min-h-screen flex-col">
      <header className="border-b border-border bg-surface">
        <div className="mx-auto flex max-w-7xl flex-wrap
          items-center justify-between gap-4 px-6 py-4">

          <Link
            to="/"
            className="flex items-center gap-2 text-xl font-bold"
          >
            <ShieldCheck className="size-7 text-primary" />
            CryptoFlow
          </Link>

          <nav
            aria-label="Main navigation"
            className="flex flex-wrap items-center gap-1"
          >
            {navigation.map(({ label, path }) => (
              <NavLink
                key={path}
                to={path}
                end={path === '/'}
                className={({ isActive }) =>
                  `rounded-lg px-3 py-2 text-sm font-medium
                  transition-colors ${
                    isActive
                      ? 'bg-primary/10 text-primary'
                      : 'text-muted hover:bg-surface-hover hover:text-foreground'
                  }`
                }
              >
                {label}
              </NavLink>
            ))}
          </nav>

          <div className="flex items-center gap-3">
            <Link
              to="/login"
              className="px-3 py-2 text-sm font-medium
                text-muted hover:text-foreground"
            >
              Log in
            </Link>

            <Link
              to="/register"
              className="rounded-lg bg-primary px-4 py-2
                text-sm font-semibold text-background
                hover:bg-primary-hover"
            >
              Register
            </Link>
          </div>
        </div>
      </header>

      <main className="mx-auto w-full max-w-7xl flex-1
        px-6 py-10">
        <Outlet />
      </main>

      <footer className="border-t border-border px-6 py-5
        text-center text-sm text-muted">
        CryptoFlow · Cryptographic Processing & Benchmarking
      </footer>
    </div>
  )
}