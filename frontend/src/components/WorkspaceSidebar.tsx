import {
  ShieldCheck,
  LayoutDashboard,
  LockKeyhole,
  UnlockKeyhole,
  History,
  ListChecks,
  BarChart3,
  House,
} from 'lucide-react'

import { Link, NavLink } from 'react-router'

const navigationGroups = [
  {
    title: 'WORKSPACE',
    items: [
      {
        label: 'Dashboard',
        path: '/dashboard',
        icon: LayoutDashboard,
      },
      {
        label: 'Encrypt',
        path: '/encrypt',
        icon: LockKeyhole,
      },
      {
        label: 'Decrypt',
        path: '/decrypt',
        icon: UnlockKeyhole,
      },
      {
        label: 'History',
        path: '/history',
        icon: History,
      },
    ],
  },
  {
    title: 'RESEARCH',
    items: [
      {
        label: 'Jobs',
        path: '/jobs',
        icon: ListChecks,
      },
      {
        label: 'Benchmarks',
        path: '/benchmarks',
        icon: BarChart3,
      },
    ],
  },
]

export default function WorkspaceSidebar() {
  return (
    <aside className="flex shrink-0 flex-col
      border-b border-border bg-surface
      lg:sticky lg:top-0 lg:h-screen lg:w-64
      lg:overflow-y-auto lg:border-r lg:border-b-0">

      <div className="border-b border-border px-5 py-5">
        <Link
          to="/"
          className="flex items-center gap-3"
        >
          <ShieldCheck
            className="size-8 shrink-0 text-primary"
          />

          <div>
            <p className="text-xl font-bold tracking-tight">
              CryptoFlow
            </p>

            <p className="text-xs text-muted">
              Cryptographic Workspace
            </p>
          </div>
        </Link>
      </div>

      <nav
        aria-label="Workspace navigation"
        className="flex-1 space-y-6 p-4"
      >
        {navigationGroups.map((group) => (
          <section key={group.title}>
            <h2 className="mb-3 px-3 text-xs
              font-semibold tracking-wider text-muted">
              {group.title}
            </h2>

            <div className="grid grid-cols-2
              gap-1 sm:grid-cols-4 lg:grid-cols-1">

              {group.items.map(
                ({ label, path, icon: Icon }) => (
                  <NavLink
                    key={path}
                    to={path}
                    end
                    className={({ isActive }) =>
                      `flex items-center gap-3 rounded-lg
                      px-3 py-3 text-sm font-medium
                      transition-colors ${
                        isActive
                          ? 'bg-primary/10 text-primary'
                          : 'text-muted hover:bg-surface-hover hover:text-foreground'
                      }`
                    }
                  >
                    <Icon className="size-5 shrink-0" />

                    <span>{label}</span>
                  </NavLink>
                ),
              )}
            </div>
          </section>
        ))}
      </nav>

      <div className="border-t border-border p-4">
        <Link
          to="/"
          className="flex items-center gap-3
            rounded-lg px-3 py-3 text-sm
            text-muted hover:bg-surface-hover
            hover:text-foreground"
        >
          <House className="size-5" />
          Back to Home
        </Link>
      </div>
    </aside>
  )
}
