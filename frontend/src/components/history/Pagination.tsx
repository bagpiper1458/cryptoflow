import {
  ChevronLeft,
  ChevronRight,
  ChevronsLeft,
  ChevronsRight,
} from 'lucide-react'

import {
  MAX_PAGE_INDEX,
} from '../../hooks/useOperationHistory'

import {
  formatNumber,
} from '../../utils/formatters'

interface PaginationProps {
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
  onPageChange: (page: number) => void
}

const buttonClassName =
  'inline-flex size-9 shrink-0 items-center ' +
  'justify-center rounded-lg border border-border ' +
  'text-sm font-medium hover:bg-surface-hover ' +
  'disabled:opacity-40'

function getVisiblePages(
  currentPage: number,
  accessiblePages: number,
): number[] {
  const count = Math.min(5, accessiblePages)

  const start = Math.max(
    0,
    Math.min(
      currentPage - Math.floor(count / 2),
      accessiblePages - count,
    ),
  )

  return Array.from(
    { length: count },
    (_, index) => start + index,
  )
}

export default function Pagination({
  page,
  size,
  totalElements,
  totalPages,
  hasNext,
  onPageChange,
}: PaginationProps) {
  if (totalElements === 0 || totalPages === 0) {
    return null
  }

  const accessiblePages = Math.min(
    totalPages,
    MAX_PAGE_INDEX + 1,
  )

  const lastPage = accessiblePages - 1

  const visiblePages = getVisiblePages(
    page,
    accessiblePages,
  )

  const firstItem = page * size + 1

  const lastItem = Math.min(
    (page + 1) * size,
    totalElements,
  )

  const canGoPrevious = page > 0

  const canGoNext = hasNext && page < lastPage

  return (
    <div
      className="space-y-4 border-t
        border-border pt-4"
    >
      <div
        className="flex flex-wrap items-center
          justify-between gap-2"
      >
        <p className="text-sm text-muted">
          Showing {formatNumber(firstItem)}–
          {formatNumber(lastItem)} of{' '}
          {formatNumber(totalElements)} operations
        </p>

        <p className="text-sm text-muted">
          Page {formatNumber(page + 1)} of{' '}
          {formatNumber(totalPages)}
        </p>
      </div>

      <nav
        aria-label="Operation history pagination"
        className="flex flex-wrap items-center
          justify-center gap-2"
      >
        <button
          type="button"
          aria-label="First page"
          title="First page"
          disabled={!canGoPrevious}
          onClick={() => onPageChange(0)}
          className={buttonClassName}
        >
          <ChevronsLeft className="size-4" />
        </button>

        <button
          type="button"
          aria-label="Previous page"
          title="Previous page"
          disabled={!canGoPrevious}
          onClick={() => onPageChange(page - 1)}
          className={buttonClassName}
        >
          <ChevronLeft className="size-4" />
        </button>

        {visiblePages.map((pageIndex) => (
          <button
            key={pageIndex}
            type="button"
            aria-label={`Page ${pageIndex + 1}`}
            aria-current={
              pageIndex === page ? 'page' : undefined
            }
            onClick={() => onPageChange(pageIndex)}
            className={
              pageIndex === page
                ? `${buttonClassName}
                  border-primary bg-primary
                  text-background hover:bg-primary-hover`
                : buttonClassName
            }
          >
            {pageIndex + 1}
          </button>
        ))}

        <button
          type="button"
          aria-label="Next page"
          title="Next page"
          disabled={!canGoNext}
          onClick={() => onPageChange(page + 1)}
          className={buttonClassName}
        >
          <ChevronRight className="size-4" />
        </button>

        <button
          type="button"
          aria-label="Last accessible page"
          title="Last accessible page"
          disabled={page >= lastPage}
          onClick={() => onPageChange(lastPage)}
          className={buttonClassName}
        >
          <ChevronsRight className="size-4" />
        </button>
      </nav>

      {totalPages > accessiblePages && (
        <p className="text-center text-xs text-muted">
          The API limits direct navigation to the
          first {formatNumber(accessiblePages)} pages.
        </p>
      )}
    </div>
  )
}