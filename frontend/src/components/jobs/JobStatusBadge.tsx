import { Ban, CircleCheck, CircleX, Clock3, LoaderCircle } from 'lucide-react'
import type { JobStatus } from '../../types/jobs'

const styles = {
  QUEUED: { label: 'Queued', icon: Clock3, color: 'bg-warning/10 text-amber-300' },
  RUNNING: { label: 'Running', icon: LoaderCircle, color: 'bg-primary/10 text-primary' },
  SUCCEEDED: { label: 'Succeeded', icon: CircleCheck, color: 'bg-success/10 text-green-300' },
  FAILED: { label: 'Failed', icon: CircleX, color: 'bg-danger/10 text-red-300' },
  CANCELLED: { label: 'Cancelled', icon: Ban, color: 'bg-surface-hover text-slate-200' },
}

export default function JobStatusBadge({ status }: { status: JobStatus }) {
  const { label, icon: Icon, color } = styles[status]

  return (
    <span className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-medium ${color}`}>
      <Icon aria-hidden="true" className={`size-3.5 ${status === 'RUNNING' ? 'motion-safe:animate-spin' : ''}`} />
      {label}
    </span>
  )
}
