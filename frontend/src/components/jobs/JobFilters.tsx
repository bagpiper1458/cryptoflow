import { jobStatuses, type JobStatus } from '../../types/jobs'

interface JobFiltersProps {
  status?: JobStatus
  size: number
  onStatus: (status?: JobStatus) => void
  onSize: (size: number) => void
}

const field = 'rounded-lg border border-border bg-background px-2 py-2 text-sm text-foreground'

export default function JobFilters({ status, size, onStatus, onSize }: JobFiltersProps) {
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 text-sm text-muted">
      <label className="flex items-center gap-2">
        Status
        <select
          className={field}
          value={status ?? ''}
          onChange={event => onStatus(jobStatuses.find(s => s === event.target.value))}
        >
          <option value="">All statuses</option>
          {jobStatuses.map(s => (
            <option key={s} value={s}>{s[0] + s.slice(1).toLowerCase()}</option>
          ))}
        </select>
      </label>
      <label className="flex items-center gap-2">
        Rows per page
        <select className={field} value={size} onChange={event => onSize(Number(event.target.value))}>
          {[5, 10, 20, 32].map(count => <option key={count}>{count}</option>)}
        </select>
      </label>
    </div>
  )
}
