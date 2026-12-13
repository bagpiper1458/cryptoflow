import {
  History,
  LockKeyhole,
  UnlockKeyhole,
  ArrowRight,
} from 'lucide-react'

import { Link } from 'react-router'

import type {
  OperationResponse,
} from '../../types/crypto'

import {
  formatDateTime,
} from '../../utils/formatters'

interface RecentActivityProps {
  operations: OperationResponse[]
}

export default function RecentActivity({
  operations,
}: RecentActivityProps) {
  return (
    <section
      className="min-w-0 rounded-xl border
        border-border bg-surface p-6"
    >
      <div
        className="flex flex-wrap items-center
          justify-between gap-3"
      >
        <div>
          <h2 className="text-lg font-semibold">
            Recent Activity
          </h2>

          <p className="mt-1 text-sm text-muted">
            Your latest cryptographic operations.
          </p>
        </div>

        <Link
          to="/history"
          className="inline-flex items-center gap-1
            text-sm font-medium text-primary hover:underline"
        >
          View all
          <ArrowRight className="size-4" />
        </Link>
      </div>

      {operations.length === 0 ? (
        <div
          className="flex min-h-64 flex-col items-center
            justify-center text-center"
        >
          <History className="mb-4 size-12 text-muted" />

          <p className="font-medium">
            No recent activity
          </p>

          <p className="mt-2 text-sm text-muted">
            Your successful operations will appear here.
          </p>

          <Link
            to="/encrypt"
            className="mt-5 rounded-lg bg-primary
              px-4 py-2 text-sm font-semibold
              text-background hover:bg-primary-hover"
          >
            Start encrypting
          </Link>
        </div>
      ) : (
        <ul className="mt-5 divide-y divide-border">
          {operations.map((operation) => {
            const isEncrypt =
              operation.operationType === 'ENCRYPT'

            const Icon = isEncrypt
              ? LockKeyhole
              : UnlockKeyhole

            return (
              <li
                key={operation.id}
                className="flex flex-wrap items-center
                  gap-3 py-4"
              >
                <div
                  className={`flex size-10 shrink-0
                    items-center justify-center rounded-lg ${
                      isEncrypt
                        ? 'bg-primary/10 text-primary'
                        : 'bg-violet-400/10 text-violet-400'
                    }`}
                >
                  <Icon className="size-5" />
                </div>

                <div className="min-w-0 flex-1">
                  <p className="text-sm font-semibold">
                    {isEncrypt
                      ? 'Encryption'
                      : 'Decryption'}
                  </p>

                  <p className="mt-1 text-xs text-muted">
                    Operation #{operation.id}
                  </p>
                </div>

                <time
                  dateTime={operation.createdAt}
                  className="text-xs text-muted"
                >
                  {formatDateTime(operation.createdAt)}
                </time>
              </li>
            )
          })}
        </ul>
      )}
    </section>
  )
}