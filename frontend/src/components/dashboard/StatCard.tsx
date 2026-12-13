import type { LucideIcon } from 'lucide-react'

import { formatNumber } from '../../utils/formatters'

interface StatCardProps {
  title: string
  value: number
  description: string
  icon: LucideIcon
  iconClassName?: string
}

export default function StatCard({
  title,
  value,
  description,
  icon: Icon,
  iconClassName = 'text-primary',
}: StatCardProps) {
  return (
    <article
      className="min-w-0 rounded-xl border border-border
        bg-surface p-5"
    >
      <div
        className="mb-4 flex items-center
          justify-between gap-3"
      >
        <h2 className="text-sm font-medium text-muted">
          {title}
        </h2>

        <Icon
          className={`size-6 shrink-0 ${iconClassName}`}
        />
      </div>

      <p
        className="break-all text-3xl font-bold
          tracking-tight tabular-nums"
      >
        {formatNumber(value)}
      </p>

      <p className="mt-2 text-xs text-muted">
        {description}
      </p>
    </article>
  )
}