import { AlertTriangle, Ban, CheckCircle2, ListChecks, X } from 'lucide-react'
import type { JobFailure, JobStatusResponse } from '../../types/jobs'

import JobStatusBadge from './JobStatusBadge'

interface JobDetailsProps {
  job: JobStatusResponse | null
  selectedId: string | null
  unavailable: boolean
  pending: 'submit' | 'cancel' | null
  coolingDown: boolean
  onCancel: (id: string) => void
  onClose: () => void
}

const failures: Record<JobFailure['code'], string> = {
  QUEUE_TIMEOUT: 'The job exceeded its queue time limit.',
  EXECUTION_TIMEOUT: 'The job exceeded its execution time limit.',
  EXECUTION_FAILED: 'The job could not be completed.',
}

const timestamp = new Intl.DateTimeFormat('en-US', {
  dateStyle: 'medium', timeStyle: 'medium',
})

export default function JobDetails({
  job, selectedId, unavailable, pending, coolingDown, onCancel, onClose,
}: JobDetailsProps) {
  const events = [
    ['Submitted', job?.submittedAt],
    ['Started', job?.startedAt],
    ['Completed', job?.completedAt],
    ['Expires', job?.expiresAt],
  ] as const

  return (
    <div className="space-y-5 p-4 sm:p-6">
      <div className="flex items-center justify-between gap-2">
        <h2 id="job-details-title" className="text-lg font-semibold">Job details</h2>
        {selectedId && (
          <button
            type="button"
            aria-label="Close job details"
            onClick={onClose}
            className="rounded-lg p-2 text-muted hover:bg-surface-hover hover:text-foreground"
          >
            <X className="size-4" />
          </button>
        )}
      </div>
      {!selectedId && (
        <div className="rounded-lg border border-dashed border-slate-600 px-5 py-8 text-center">
          <ListChecks aria-hidden="true" className="mx-auto mb-3 size-7 text-primary" />
          <p className="text-sm text-muted">Select a job to see its timeline and verification result.</p>
        </div>
      )}
      {selectedId && (
        <div>
          <p className="mb-2 text-xs font-medium text-muted">Job ID</p>
          <p className="break-all font-mono text-sm">{selectedId}</p>
        </div>
      )}
      {selectedId && !job && (
        <p role="status" className="text-sm text-muted">
          {unavailable ? 'Job details are currently unavailable.' : 'Loading job details…'}
        </p>
      )}
      {job && (
        <>
          <JobStatusBadge status={job.status} />
          {job.status === 'SUCCEEDED' && (
            <div className="space-y-4 rounded-lg bg-background/70 p-4 text-sm">
              {job.result.allMatched ? (
                <p className="flex items-start gap-2 font-medium text-green-300">
                  <CheckCircle2 aria-hidden="true" className="mt-0.5 size-4 shrink-0" />
                  All comparisons matched
                </p>
              ) : (
                <p className="flex items-start gap-2 font-medium text-amber-300">
                  <AlertTriangle aria-hidden="true" className="mt-0.5 size-4 shrink-0" />
                  Completed — Comparison mismatch
                </p>
              )}
              <dl className="grid grid-cols-[1fr_auto] gap-2">
                <dt className="text-muted">Matrix type</dt><dd>{job.result.matrixType}</dd>
                <dt className="text-muted">Dimension</dt><dd>{job.result.dimension}</dd>
                <dt className="text-muted">Vectors verified</dt><dd>{job.result.vectorsVerified}</dd>
              </dl>
            </div>
          )}
          {job.status === 'FAILED' && (
            <p className="rounded-lg bg-danger/10 p-3 text-sm text-red-300">
              {failures[job.error.code] ?? failures.EXECUTION_FAILED}
            </p>
          )}
          <div className="border-t border-border pt-4">
            <h3 className="mb-3 text-sm font-semibold">Timeline <span className="font-normal text-muted">(local time)</span></h3>
            <dl className="space-y-3 text-sm">
              {events.map(([label, value]) => value && (
                <div className="flex flex-wrap justify-between gap-x-2 gap-y-1" key={label}>
                  <dt className="text-muted">{label}</dt>
                  <dd><time dateTime={value}>{timestamp.format(new Date(value))}</time></dd>
                </div>
              ))}
            </dl>
          </div>
          {job.status === 'QUEUED' && (
            <button
              type="button"
              disabled={pending !== null || coolingDown}
              onClick={() => onCancel(job.jobId)}
              className="flex w-full items-center justify-center gap-2 rounded-lg border
                border-danger/40 px-3 py-2.5 text-sm font-medium text-red-300
                hover:bg-danger/10 disabled:opacity-50"
            >
              <Ban aria-hidden="true" className="size-4" />
              {pending === 'cancel' ? 'Cancelling…' : 'Cancel job'}
            </button>
          )}
        </>
      )}
    </div>
  )
}
