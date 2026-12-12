import {
  ShieldCheck,
  LogOut,
  UserCircle,
} from 'lucide-react'

import {
  Link,
  NavLink,
  Outlet,
  useNavigate,
} from 'react-router'

import { useAuth } from '../hooks/useAuth'

const navigation = [
  { label: 'Home', path: '/' },
  { label: 'Benchmarks', path: '/benchmarks' },
]

export default function PublicLayout() {
  const { isAuthenticated, user, signOut } = useAuth()

  const navigate = useNavigate()

  function handleLogout() {
    signOut()

    void navigate('/login', {
      replace: true,
    })
  }

  return (
    <div className="flex min-h-screen flex-col">
      <header className="border-b border-border bg-surface">
        <div className="mx-auto flex max-w-7xl flex-wrap
          items-center justify-between gap-4 px-6 py-4">

          <Link
            to="/"
            className="flex items-center gap-2
              text-xl font-bold"
          >
            <ShieldCheck className="size-7 text-primary" />
            CryptoFlow
          </Link>

          <nav
            aria-label="Public navigation"
            className="flex flex-wrap items-center gap-1"
          >
            {navigation.map(({ label, path }) => (
              <NavLink
                key={path}
                to={path}
                end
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

            {isAuthenticated && (
              <NavLink
                to="/dashboard"
                className="rounded-lg px-3 py-2 text-sm
                  font-medium text-muted
                  hover:bg-surface-hover
                  hover:text-foreground"
              >
                Dashboard
              </NavLink>
            )}
          </nav>

          {isAuthenticated ? (
            <div className="flex flex-wrap items-center gap-3">
              <div className="flex min-w-0 items-center
                gap-2 text-sm text-muted">

                <UserCircle className="size-5 shrink-0" />

                <span className="max-w-40 truncate">
                  {user?.username}
                </span>
              </div>

              <button
                type="button"
                onClick={handleLogout}
                className="inline-flex items-center gap-2
                  rounded-lg border border-border
                  px-3 py-2 text-sm font-medium
                  hover:bg-surface-hover"
              >
                <LogOut className="size-4" />
                Log out
              </button>
            </div>
          ) : (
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
                className="rounded-lg bg-primary
                  px-4 py-2 text-sm font-semibold
                  text-background hover:bg-primary-hover"
              >
                Register
              </Link>
            </div>
          )}
        </div>
      </header>

      <main className="mx-auto w-full max-w-7xl
        flex-1 px-4 py-10 sm:px-6">
        <Outlet />
      </main>

      <footer className="border-t border-border
        px-6 py-5 text-center text-sm text-muted">
        CryptoFlow · Cryptographic Processing & Benchmarking
      </footer>
    </div>
  )
}