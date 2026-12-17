import { LoaderCircle } from 'lucide-react'

export default function PageLoading() {
  return (
    <div
      role="status"
      aria-live="polite"
      className="flex min-h-64 flex-col items-center
        justify-center gap-3"
    >
      <LoaderCircle
        aria-hidden="true"
        className="size-8 animate-spin text-primary
          motion-reduce:animate-none"
      />

      <p className="text-sm text-muted">
        Loading page...
      </p>
    </div>
  )
}