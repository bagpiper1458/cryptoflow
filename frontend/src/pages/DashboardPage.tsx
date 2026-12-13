import {
  Activity,
  LockKeyhole,
  UnlockKeyhole,
  RefreshCw,
  LoaderCircle,
  AlertCircle,
  Server,
} from 'lucide-react'

import { Link } from 'react-router'

import { useAuth } from '../hooks/useAuth'
import { useDashboard } from '../hooks/useDashboard'

import BackendStatus from '../components/BackendStatus'

import StatCard from
  '../components/dashboard/StatCard'

import OperationDistribution from
  '../components/dashboard/OperationDistribution'

import RecentActivity from
  '../components/dashboard/RecentActivity'

interface DashboardContentProps {
  accessToken: string
}

function DashboardContent({
  accessToken,
}: DashboardContentProps) {
  const { state, refresh } =
    useDashboard(accessToken)

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap gap-3">
        <Link
          to="/encrypt"
          className="inline-flex items-center gap-2
            rounded-lg bg-primary px-4 py-2.5
            text-sm font-semibold text-background
            hover:bg-primary-hover"
        >
          <LockKeyhole className="size-4" />
          Encrypt Data
        </Link>

        <Link
          to="/decrypt"
          className="inline-flex items-center gap-2
            rounded-lg border border-border
            px-4 py-2.5 text-sm font-medium
            hover:bg-surface"
        >
          <UnlockKeyhole className="size-4" />
          Decrypt Data
        </Link>

        <button
          type="button"
          onClick={refresh}
          disabled={state.status === 'loading'}
          className="inline-flex items-center gap-2
            rounded-lg border border-border
            px-4 py-2.5 text-sm text-muted
            hover:bg-surface hover:text-foreground
            disabled:opacity-50"
        >
          <RefreshCw
            className={`size-4 ${
              state.status === 'loading'
                ? 'animate-spin'
                : ''
            }`}
          />

          Refresh
        </button>
      </div>

      {state.status === 'loading' && (
        <div
          role="status"
          className="flex min-h-64 items-center
            justify-center gap-3 rounded-xl
            border border-border bg-surface"
        >
          <LoaderCircle
            className="size-6 animate-spin text-primary"
          />

          <span className="text-sm text-muted">
            Loading dashboard...
          </span>
        </div>
      )}

      {state.status === 'error' && (
        <div
          role="alert"
          className="flex flex-col items-center
            rounded-xl border border-danger/30
            bg-danger/5 p-8 text-center"
        >
          <AlertCircle
            className="mb-4 size-10 text-danger"
          />

          <h2 className="text-lg font-semibold">
            Unable to load dashboard
          </h2>

          <p className="mt-2 text-sm text-muted">
            {state.message}
          </p>

          <button
            type="button"
            onClick={refresh}
            className="mt-5 inline-flex items-center
              gap-2 rounded-lg border border-border
              px-4 py-2 text-sm font-medium
              hover:bg-surface"
          >
            <RefreshCw className="size-4" />

            Try again
          </button>
        </div>
      )}

      {state.status === 'success' && (
        <>
          <div
            className="grid gap-4 sm:grid-cols-2
              xl:grid-cols-4"
          >
            <StatCard
              title="Total Operations"
              value={
                state.data.statistics.totalOperations
              }
              description="All successful operations"
              icon={Activity}
            />

            <StatCard
              title="Encryptions"
              value={
                state.data.statistics.encryptionCount
              }
              description="Successful encryption operations"
              icon={LockKeyhole}
            />

            <StatCard
              title="Decryptions"
              value={
                state.data.statistics.decryptionCount
              }
              description="Successful decryption operations"
              icon={UnlockKeyhole}
              iconClassName="text-violet-400"
            />

            <article
              className="min-w-0 rounded-xl
                border border-border bg-surface p-5"
            >
              <div
                className="flex items-center
                  justify-between gap-3"
              >
                <h2
                  className="text-sm font-medium text-muted"
                >
                  Backend Status
                </h2>

                <Server className="size-6 text-primary" />
              </div>

              <BackendStatus />
            </article>
          </div>

          <div className="grid gap-6 xl:grid-cols-2">
            <OperationDistribution
              statistics={state.data.statistics}
            />

            <RecentActivity
              operations={state.data.recentOperations}
            />
          </div>
        </>
      )}
    </div>
  )
}

export default function DashboardPage() {
  const { user, accessToken } = useAuth()

  if (!accessToken || !user) {
    return null
  }

  return (
    <section className="space-y-8">
      <div>
        <h1 className="text-3xl font-bold tracking-tight">
          Dashboard
        </h1>

        <p className="mt-2 break-words text-muted">
          Welcome back, {user.username}.
          Here is an overview of your cryptographic activity.
        </p>
      </div>

      <DashboardContent
        key={accessToken}
        accessToken={accessToken}
      />
    </section>
  )
}