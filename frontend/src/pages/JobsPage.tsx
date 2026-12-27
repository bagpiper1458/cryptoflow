import { useRef } from 'react'
import { Activity, RefreshCw } from 'lucide-react'

import JobDetails from '../components/jobs/JobDetails'
import JobFilters from '../components/jobs/JobFilters'
import JobList from '../components/jobs/JobList'
import JobPagination from '../components/jobs/JobPagination'
import MatrixJobForm from '../components/jobs/MatrixJobForm'
import { useJobs } from '../hooks/useJobs'

export default function JobsPage() {
  const jobs = useJobs()
  const { actions, activeCount, data, query, error, selectedId } = jobs
  const { feedback, pending, coolingDown } = actions
  const details = useRef<HTMLElement>(null)
  const list = useRef<HTMLElement>(null)

  return (
    <div className="min-w-0 space-y-6 [&_:focus-visible]:outline-2
      [&_:focus-visible]:outline-offset-2 [&_:focus-visible]:outline-primary">
      <header className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold tracking-tight">Matrix Jobs</h1>
          <p className="mt-2 text-muted">
            Compare Naive and Dynamic matrix multiplication on the same vectors.
          </p>
        </div>
        {activeCount !== null && (
          <p className="flex items-center gap-2 text-sm text-muted">
            <Activity aria-hidden="true" className="size-4 text-primary" />
            Active across all pages
            <strong className="text-foreground">{activeCount}</strong>
          </p>
        )}
      </header>

      {jobs.status !== 'idle' && (
        <MatrixJobForm onSubmit={actions.submit} pending={pending} coolingDown={coolingDown} />
      )}
      <div role="status" className="text-sm empty:hidden">
        {feedback?.kind === 'accepted' && (
          <p className="break-all text-primary">
            Submission accepted. Job ID <span className="font-mono">{feedback.response.jobId}</span>
          </p>
        )}
        {feedback?.kind === 'cancelled' && (
          <p className="break-all text-green-300">
            Cancellation confirmed. Job ID <span className="font-mono">{feedback.response.jobId}</span>
          </p>
        )}
        {feedback?.kind === 'error' && feedback.error.kind !== 'rate' && (
          <p className="text-amber-300">{feedback.error.message}</p>
        )}
      </div>

      <div className="grid min-w-0 items-start gap-6 xl:grid-cols-[minmax(0,1fr)_22rem]">
        <section
          aria-labelledby="jobs-title"
          ref={list}
          tabIndex={-1}
          className="min-w-0 rounded-xl border border-border bg-surface"
        >
          <div className="space-y-4 border-b border-border p-4 sm:p-6">
            <div className="flex flex-wrap items-center justify-between gap-3">
              <h2 className="text-lg font-semibold" id="jobs-title">Your jobs</h2>
              <button
                type="button"
                disabled={jobs.status === 'idle' || jobs.refreshing || error?.kind === 'rate'}
                onClick={jobs.refresh}
                className="inline-flex items-center gap-2 rounded-lg border border-border px-3
                  py-2 text-sm font-medium hover:bg-surface-hover disabled:opacity-60"
              >
                <RefreshCw aria-hidden="true" className={`size-4 ${jobs.refreshing ? 'motion-safe:animate-spin' : ''}`} />
                Refresh
              </button>
            </div>
            <JobFilters
              status={query.status}
              size={query.size}
              onStatus={jobs.setStatus}
              onSize={jobs.setSize}
            />
            <p className="text-xs leading-relaxed text-muted">
              Newest first · Local time · Jobs expire five minutes after completion.
            </p>
          </div>
          <JobList
            status={jobs.status}
            jobs={data?.jobs}
            selectedId={selectedId}
            filtered={!!query.status}
            message={error?.kind === 'rate' ? 'Updates paused due to rate limiting. We’ll retry automatically.' : error?.message}
            onSelect={id => {
              jobs.selectJob(id)
              details.current?.focus()
            }}
          />
          {data && <JobPagination data={data} onPage={jobs.setPage} />}
        </section>

        <section
          id="job-details"
          aria-labelledby="job-details-title"
          ref={details}
          tabIndex={-1}
          className="min-w-0 rounded-xl border border-border bg-surface xl:sticky xl:top-6"
        >
          <JobDetails
            job={jobs.selected}
            selectedId={selectedId}
            unavailable={!!error}
            pending={pending}
            coolingDown={coolingDown}
            onCancel={actions.cancel}
            onClose={() => {
              jobs.selectJob(null)
              list.current?.focus()
            }}
          />
        </section>
      </div>
    </div>
  )
}
