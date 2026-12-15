import { useState } from 'react'

import {
  Activity,
  LockKeyhole,
  UnlockKeyhole,
  History,
  RefreshCw,
  LoaderCircle,
  AlertCircle,
  ShieldCheck,
} from 'lucide-react'

import { Link } from 'react-router'

import { useAuth } from '../hooks/useAuth'

import {
  useOperationHistory,
  DEFAULT_PAGE_SIZE,
  PAGE_SIZES,
  MAX_PAGE_INDEX,
} from '../hooks/useOperationHistory'

import StatCard from '../components/dashboard/StatCard'

import OperationTable from
  '../components/history/OperationTable'

import Pagination from
  '../components/history/Pagination'

interface HistoryContentProps {
  accessToken: string
}

function LoadingState({
  message,
}: {
  message: string
}) {
  return (
    <div
      role="status"
      className="flex min-h-32 items-center
        justify-center gap-3 rounded-xl
        border border-border bg-surface p-6"
    >
      <LoaderCircle
        className="size-5 shrink-0 animate-spin text-primary"
      />

      <span className="text-sm text-muted">
        {message}
      </span>
    </div>
  )
}

function ErrorState({
  title,
  message,
  onRetry,
  disabled,
}: {
  title: string
  message: string
  onRetry: () => void
  disabled: boolean
}) {
  return (
    <div
      role="alert"
      className="flex flex-col items-center
        rounded-xl border border-danger/30
        bg-danger/5 p-6 text-center"
    >
      <AlertCircle
        className="mb-3 size-8 text-danger"
      />

      <h2 className="font-semibold">
        {title}
      </h2>

      <p className="mt-2 break-words text-sm text-muted">
        {message}
      </p>

      <button
        type="button"
        onClick={onRetry}
        disabled={disabled}
        className="mt-4 inline-flex items-center
          gap-2 rounded-lg border border-border
          px-4 py-2 text-sm font-medium
          hover:bg-surface-hover disabled:opacity-50"
      >
        <RefreshCw className="size-4" />
        Try again
      </button>
    </div>
  )
}

function HistoryContent({
  accessToken,
}: HistoryContentProps) {
  const [page, setPage] = useState(0)

  const [size, setSize] = useState(DEFAULT_PAGE_SIZE)

  const {
    historyState,
    statisticsState,
    refresh,
  } = useOperationHistory(
    accessToken,
    page,
    size,
  )

  const isLoading =
    historyState.status === 'loading' ||
    statisticsState.status === 'loading'

  function handlePageChange(nextPage: number) {
    if (
      !Number.isInteger(nextPage) ||
      nextPage < 0 ||
      nextPage > MAX_PAGE_INDEX
    ) {
      return
    }

    setPage(nextPage)
  }

  function handleSizeChange(nextSize: number) {
    if (!PAGE_SIZES.some(
      (allowedSize) => allowedSize === nextSize,
    )) {
      return
    }

    setSize(nextSize)
    setPage(0)
  }

  return (
    <div className="min-w-0 space-y-6">
      {/* Statistics summary */}
      {statisticsState.status === 'loading' && (
        <LoadingState message="Loading statistics..." />
      )}

      {statisticsState.status === 'error' && (
        <ErrorState
          title="Unable to load statistics"
          message={statisticsState.message}
          onRetry={refresh}
          disabled={isLoading}
        />
      )}

      {statisticsState.status === 'success' && (
        <div
          className="grid gap-4 sm:grid-cols-2
            xl:grid-cols-3"
        >
          <StatCard
            title="Total Operations"
            value={
              statisticsState.data.totalOperations
            }
            description="All successful operations"
            icon={Activity}
          />

          <StatCard
            title="Encryptions"
            value={
              statisticsState.data.encryptionCount
            }
            description="Successful encryption operations"
            icon={LockKeyhole}
          />

          <StatCard
            title="Decryptions"
            value={
              statisticsState.data.decryptionCount
            }
            description="Successful decryption operations"
            icon={UnlockKeyhole}
            iconClassName="text-violet-400"
          />
        </div>
      )}

      {/* Operation history */}
      <section
        className="min-w-0 space-y-5 rounded-xl
          border border-border bg-surface p-4 sm:p-6"
        aria-busy={historyState.status === 'loading'}
      >
        <div
          className="flex flex-wrap items-start
            justify-between gap-4"
        >
          <div>
            <h2 className="text-lg font-semibold">
              Operations
            </h2>

            <p className="mt-1 text-sm text-muted">
              Your successful cryptographic operations,
              ordered from newest to oldest.
            </p>
          </div>

          <button
            type="button"
            onClick={refresh}
            disabled={isLoading}
            className="inline-flex items-center gap-2
              rounded-lg border border-border
              px-4 py-2 text-sm font-medium
              hover:bg-surface-hover disabled:opacity-50"
          >
            <RefreshCw
              className={`size-4 ${
                isLoading ? 'animate-spin' : ''
              }`}
            />

            Refresh
          </button>
        </div>

        {/* Page size selection */}
        <div
          className="flex flex-wrap items-center
            justify-between gap-3"
        >
          <p className="text-xs text-muted">
            Timestamps are displayed in your local time.
          </p>

          <div className="flex items-center gap-2">
            <label
              htmlFor="history-page-size"
              className="text-sm text-muted"
            >
              Rows per page
            </label>

            <select
              id="history-page-size"
              value={size}
              disabled={historyState.status === 'loading'}
              onChange={(event) =>
                handleSizeChange(
                  Number(event.target.value),
                )
              }
              className="rounded-lg border border-border
                bg-background px-3 py-2 text-sm
                outline-none focus:border-primary
                disabled:opacity-50"
            >
              {PAGE_SIZES.map((pageSize) => (
                <option
                  key={pageSize}
                  value={pageSize}
                >
                  {pageSize}
                </option>
              ))}
            </select>
          </div>
        </div>

        {/* Loading state */}
        {historyState.status === 'loading' && (
          <LoadingState
            message="Loading operation history..."
          />
        )}

        {/* Error state */}
        {historyState.status === 'error' && (
          <ErrorState
            title="Unable to load operation history"
            message={historyState.message}
            onRetry={refresh}
            disabled={isLoading}
          />
        )}

        {/* Successful response */}
        {historyState.status === 'success' && (
          <>
            {historyState.data.totalElements === 0 ? (
              <div
                className="flex min-h-64 flex-col
                  items-center justify-center
                  border-t border-border text-center"
              >
                <History
                  className="mb-4 size-12 text-muted"
                />

                <h3 className="font-semibold">
                  No operations yet
                </h3>

                <p className="mt-2 text-sm text-muted">
                  Your successful encryption and
                  decryption operations will appear here.
                </p>

                <Link
                  to="/encrypt"
                  className="mt-5 inline-flex items-center
                    gap-2 rounded-lg bg-primary
                    px-4 py-2.5 text-sm font-semibold
                    text-background hover:bg-primary-hover"
                >
                  <LockKeyhole className="size-4" />

                  Start encrypting
                </Link>

                {page > 0 && (
                  <button
                    type="button"
                    onClick={() => handlePageChange(0)}
                    className="mt-4 text-sm text-primary
                      hover:underline"
                  >
                    Return to first page
                  </button>
                )}
              </div>
            ) : historyState.data.operations.length === 0 ? (
              <div
                className="flex min-h-48 flex-col
                  items-center justify-center gap-3
                  border-t border-border text-center"
              >
                <History className="size-10 text-muted" />

                <h3 className="font-semibold">
                  No operations on this page
                </h3>

                <p className="text-sm text-muted">
                  Return to the first page to view
                  your operation history.
                </p>

                <button
                  type="button"
                  onClick={() => handlePageChange(0)}
                  className="rounded-lg border border-border
                    px-4 py-2 text-sm font-medium
                    hover:bg-surface-hover"
                >
                  Return to first page
                </button>
              </div>
            ) : (
              <>
                <OperationTable
                  operations={
                    historyState.data.operations
                  }
                />

                <Pagination
                  page={historyState.data.page}
                  size={historyState.data.size}
                  totalElements={
                    historyState.data.totalElements
                  }
                  totalPages={
                    historyState.data.totalPages
                  }
                  hasNext={historyState.data.hasNext}
                  onPageChange={handlePageChange}
                />
              </>
            )}
          </>
        )}
      </section>

      {/* Privacy information */}
      <div
        className="flex items-start gap-3 rounded-xl
          border border-primary/20 bg-primary/5 p-4"
      >
        <ShieldCheck
          className="mt-0.5 size-5 shrink-0 text-primary"
        />

        <div className="min-w-0 space-y-1">
          <p className="text-sm font-semibold">
            Privacy-conscious operation history
          </p>

          <p className="text-xs leading-relaxed text-muted">
            Operation history contains only operation
            identifiers, operation types, and timestamps.
            Encryption keys, plaintext, ciphertext,
            and additional authenticated data are not
            stored in operation records.
          </p>
        </div>
      </div>
    </div>
  )
}

export default function HistoryPage() {
  const { accessToken, user } = useAuth()

  if (!accessToken || !user) {
    return null
  }

  return (
    <section className="min-w-0 space-y-8">
      <div>
        <h1 className="text-3xl font-bold tracking-tight">
          Operation History
        </h1>

        <p className="mt-2 text-muted">
          Review your successful cryptographic operations.
        </p>
      </div>

      <HistoryContent
        key={accessToken}
        accessToken={accessToken}
      />
    </section>
  )
}