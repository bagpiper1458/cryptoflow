import {
  PieChart,
  Pie,
  ResponsiveContainer,
  Tooltip,
} from 'recharts'

import { ChartPie } from 'lucide-react'

import type {
  OperationStatisticsResponse,
} from '../../types/crypto'

import {
  formatNumber,
  formatPercentage,
} from '../../utils/formatters'

interface OperationDistributionProps {
  statistics: OperationStatisticsResponse
}

export default function OperationDistribution({
  statistics,
}: OperationDistributionProps) {
  const {
    totalOperations,
    encryptionCount,
    decryptionCount,
  } = statistics

  const data = [
    {
      name: 'Encryption',
      value: encryptionCount,
      fill: '#38bdf8',
    },
    {
      name: 'Decryption',
      value: decryptionCount,
      fill: '#a78bfa',
    },
  ]

  return (
    <section
      className="min-w-0 rounded-xl border
        border-border bg-surface p-6"
    >
      <h2 className="text-lg font-semibold">
        Operation Distribution
      </h2>

      <p className="mt-1 text-sm text-muted">
        Breakdown of your cryptographic operations.
      </p>

      {totalOperations === 0 ? (
        <div
          className="flex min-h-64 flex-col items-center
            justify-center text-center"
        >
          <ChartPie className="mb-4 size-12 text-muted" />

          <p className="font-medium">
            No operations yet
          </p>

          <p className="mt-2 text-sm text-muted">
            Complete your first encryption or decryption
            to see the distribution.
          </p>
        </div>
      ) : (
        <>
          <div className="relative mt-4 h-64 min-w-0">
            <ResponsiveContainer
              width="100%"
              height="100%"
              minWidth={0}
            >
              <PieChart>
                <Pie
                  data={data.filter(
                    (item) => item.value > 0,
                  )}
                  dataKey="value"
                  nameKey="name"
                  cx="50%"
                  cy="50%"
                  innerRadius="60%"
                  outerRadius="85%"
                  stroke="none"
                  isAnimationActive={false}
                />

                <Tooltip
                  contentStyle={{
                    backgroundColor: '#0f172a',
                    border: '1px solid #334155',
                    borderRadius: '8px',
                  }}
                  itemStyle={{
                    color: '#f8fafc',
                  }}
                  labelStyle={{
                    color: '#f8fafc',
                  }}
                />
              </PieChart>
            </ResponsiveContainer>

            <div
              className="pointer-events-none absolute inset-0
                flex flex-col items-center justify-center"
            >
              <span
                className="text-2xl font-bold tabular-nums"
              >
                {formatNumber(totalOperations)}
              </span>

              <span className="text-xs text-muted">
                Operations
              </span>
            </div>
          </div>

          <div className="mt-4 space-y-3">
            {data.map((item) => (
              <div
                key={item.name}
                className="flex flex-wrap items-center
                  justify-between gap-2"
              >
                <div className="flex items-center gap-2">
                  <span
                    className="size-3 rounded-full"
                    style={{
                      backgroundColor: item.fill,
                    }}
                  />

                  <span className="text-sm text-muted">
                    {item.name}
                  </span>
                </div>

                <div
                  className="flex items-center gap-3
                    text-sm tabular-nums"
                >
                  <span className="font-semibold">
                    {formatNumber(item.value)}
                  </span>

                  <span className="text-muted">
                    {formatPercentage(
                      item.value,
                      totalOperations,
                    )}
                  </span>
                </div>
              </div>
            ))}
          </div>
        </>
      )}
    </section>
  )
}