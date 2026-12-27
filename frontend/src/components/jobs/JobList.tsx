import { AlertCircle, ChevronRight, Inbox, LoaderCircle } from 'lucide-react'

import type { useJobs } from '../../hooks/useJobs'
import type { JobStatusResponse } from '../../types/jobs'
import { formatDateTime } from '../../utils/formatters'
import JobStatusBadge from './JobStatusBadge'

interface JobListProps {
  status: ReturnType<typeof useJobs>['status']
  jobs?: JobStatusResponse[]
  selectedId: string | null
  filtered: boolean
  message?: string
  onSelect: (id: string) => void
}

export default function JobList({
  status, jobs, selectedId, filtered, message, onSelect,
}: JobListProps) {
  if (status === 'idle') {
    return <p className="p-6 text-sm text-muted">Sign in to view your jobs.</p>
  }
  if (status === 'loading') {
    return (
      <p role="status" className="flex items-center justify-center gap-2 p-10 text-sm text-muted">
        <LoaderCircle aria-hidden="true" className="size-5 text-primary motion-safe:animate-spin" />
        Loading jobs…
      </p>
    )
  }
  if (status === 'empty') {
    return (
      <div className="px-4 py-10 text-center">
        <Inbox aria-hidden="true" className="mx-auto mb-3 size-8 text-muted" />
        <p className="font-medium">{filtered ? 'No matching jobs' : 'No jobs yet'}</p>
        <p className="mt-1 text-sm text-muted">
          {filtered ? 'Choose another status to see more jobs.' : 'Submit a verification to see it here.'}
        </p>
      </div>
    )
  }

  return (
    <>
      {(status === 'error' || status === 'stale') && (
        <div role="alert" className="flex items-start gap-2 bg-warning/5 px-4 py-3 text-sm text-amber-200 sm:px-6">
          <AlertCircle aria-hidden="true" className="mt-0.5 size-4 shrink-0" />
          <p>
            <strong>{status === 'stale' ? 'Showing the last available data.' : 'Unable to load jobs.'}</strong>
            {' '}{message}
          </p>
        </div>
      )}
      {!!jobs?.length && (
        <ul aria-label="Verification jobs" className="divide-y divide-border">
          {jobs.map(job => (
            <li key={job.jobId}>
              <button
                type="button"
                aria-label={`View details for ${job.jobId}`}
                aria-describedby={`status-${job.jobId} submitted-${job.jobId}`}
                aria-pressed={job.jobId === selectedId}
                aria-controls="job-details"
                onClick={() => onSelect(job.jobId)}
                className="grid w-full min-w-0 grid-cols-[minmax(0,1fr)_auto] items-center gap-x-3 gap-y-2
                  border-l-2 border-transparent px-4 py-4 text-left transition-colors hover:bg-surface-hover/60
                  focus-visible:-outline-offset-2 aria-pressed:border-primary aria-pressed:bg-primary/5
                  sm:grid-cols-[minmax(0,1fr)_auto_auto] sm:px-6"
              >
                <span className="min-w-0 space-y-1.5">
                  <span className="block break-all font-mono text-sm">{job.jobId}</span>
                  <time id={`submitted-${job.jobId}`} className="block text-xs text-muted" dateTime={job.submittedAt}>
                    Submitted {formatDateTime(job.submittedAt)}
                  </time>
                </span>
                <span id={`status-${job.jobId}`} className="col-start-1 sm:col-start-2 sm:row-start-1">
                  <JobStatusBadge status={job.status} />
                </span>
                <ChevronRight aria-hidden="true" className="col-start-2 row-start-1 size-4 text-muted sm:col-start-3" />
              </button>
            </li>
          ))}
        </ul>
      )}
    </>
  )
}
