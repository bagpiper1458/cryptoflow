import { ChevronLeft, ChevronRight } from 'lucide-react'
import type { JobPageResponse } from '../../types/jobs'

interface JobPaginationProps {
  data: JobPageResponse
  onPage: (page: number) => void
}

const button = 'inline-flex size-10 items-center justify-center rounded-lg ' +
  'border border-border hover:bg-surface-hover disabled:opacity-40'

export default function JobPagination({ data, onPage }: JobPaginationProps) {
  const { page, totalElements, totalPages, hasNext } = data
  if (!totalPages) return null

  return (
    <nav aria-label="Job pages" className="flex flex-wrap items-center justify-between gap-3
      border-t border-border px-4 py-3 text-sm sm:px-6">
      <span className="text-muted">
        {totalElements} {totalElements === 1 ? 'job' : 'jobs'}
      </span>
      <div className="flex items-center gap-3">
        <button type="button" aria-label="Previous page" className={button}
          disabled={page <= 0} onClick={() => onPage(page - 1)}>
          <ChevronLeft className="size-4" />
        </button>
        <span>Page {page + 1} of {totalPages}</span>
        <button type="button" aria-label="Next page" className={button}
          disabled={!hasNext || page >= totalPages - 1 || page >= 31} onClick={() => onPage(page + 1)}>
          <ChevronRight className="size-4" />
        </button>
      </div>
    </nav>
  )
}
