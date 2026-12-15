import {
  LockKeyhole,
  UnlockKeyhole,
} from 'lucide-react'

import type {
  OperationResponse,
  OperationType,
} from '../../types/crypto'

import {
  formatDateTime,
} from '../../utils/formatters'

interface OperationTableProps {
  operations: OperationResponse[]
}

function OperationBadge({
  type,
}: {
  type: OperationType
}) {
  const isEncrypt = type === 'ENCRYPT'

  const Icon = isEncrypt
    ? LockKeyhole
    : UnlockKeyhole

  return (
    <span
      className={`inline-flex items-center gap-2
        rounded-full px-3 py-1.5
        text-xs font-medium ${
          isEncrypt
            ? 'bg-primary/10 text-primary'
            : 'bg-violet-400/10 text-violet-400'
        }`}
    >
      <Icon className="size-3.5 shrink-0" />

      {isEncrypt ? 'Encryption' : 'Decryption'}
    </span>
  )
}

export default function OperationTable({
  operations,
}: OperationTableProps) {
  return (
    <>
      {/* Tablet and desktop table */}
      <div className="hidden min-w-0 overflow-x-auto sm:block">
        <table className="w-full text-left text-sm">
          <caption className="sr-only">
            Your cryptographic operation history
          </caption>

          <thead
            className="border-y border-border
              bg-background/50 text-xs text-muted"
          >
            <tr>
              <th
                scope="col"
                className="px-4 py-3 font-medium"
              >
                Operation ID
              </th>

              <th
                scope="col"
                className="px-4 py-3 font-medium"
              >
                Operation Type
              </th>

              <th
                scope="col"
                className="px-4 py-3 font-medium"
              >
                Created At
              </th>
            </tr>
          </thead>

          <tbody className="divide-y divide-border">
            {operations.map((operation) => (
              <tr
                key={operation.id}
                className="transition-colors
                  hover:bg-surface-hover/40"
              >
                <td
                  className="px-4 py-4 font-mono
                    text-xs text-muted"
                >
                  #{operation.id}
                </td>

                <td className="px-4 py-4">
                  <OperationBadge
                    type={operation.operationType}
                  />
                </td>

                <td className="px-4 py-4 text-muted">
                  <time dateTime={operation.createdAt}>
                    {formatDateTime(operation.createdAt)}
                  </time>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      {/* Mobile cards */}
      <ul className="divide-y divide-border sm:hidden">
        {operations.map((operation) => (
          <li
            key={operation.id}
            className="space-y-3 py-4"
          >
            <div
              className="flex flex-wrap items-center
                justify-between gap-2"
            >
              <OperationBadge
                type={operation.operationType}
              />

              <span
                className="break-all font-mono
                  text-xs text-muted"
              >
                #{operation.id}
              </span>
            </div>

            <time
              dateTime={operation.createdAt}
              className="block text-xs text-muted"
            >
              {formatDateTime(operation.createdAt)}
            </time>
          </li>
        ))}
      </ul>
    </>
  )
}