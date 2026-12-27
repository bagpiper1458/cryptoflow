// @vitest-environment jsdom

import '../../test/setup'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { page, queued, running, cancelled } from '../../test/mocks/jobHandlers'
import type { JobStatusResponse } from '../../types/jobs'

import JobFilters from './JobFilters'
import JobList from './JobList'
import JobPagination from './JobPagination'

const props = { selectedId: null, filtered: false, onSelect: vi.fn() }

describe('JobList', () => {
  it.each([
    ['loading', 'Loading jobs'],
    ['idle', 'Sign in'],
    ['error', 'Unable to load jobs'],
  ] as const)('distinguishes %s from a successful empty page', (status, text) => {
    render(<JobList {...props} status={status} message="Read failed" />)
    expect(screen.getByText(new RegExp(text))).toBeInTheDocument()
    expect(screen.queryByText('No jobs yet')).not.toBeInTheDocument()
    if (status === 'error') expect(screen.getByRole('alert')).toHaveTextContent('Read failed')
  })

  it('distinguishes new accounts from empty filtered results', () => {
    const { rerender } = render(<JobList {...props} status="empty" jobs={[]} />)
    expect(screen.getByText('No jobs yet')).toBeInTheDocument()
    rerender(<JobList {...props} status="empty" filtered jobs={[]} />)
    expect(screen.getByText('No matching jobs')).toBeInTheDocument()
  })

  it('renders full identifiers, local submission times and five text labels in server order', () => {
    const jobs: JobStatusResponse[] = [queued, running,
      { ...cancelled, jobId: queued.jobId.slice(0, -1) + '3' },
      { ...cancelled, jobId: queued.jobId.slice(0, -1) + '4', status: 'FAILED',
        error: { code: 'QUEUE_TIMEOUT', message: 'Expired.' } },
      { ...cancelled, jobId: queued.jobId.slice(0, -1) + '5', status: 'SUCCEEDED',
        startedAt: '2026-01-01T00:00:01Z',
        result: { matrixType: 'TOEPLITZ', dimension: 128, vectorsVerified: 16, allMatched: true } },
    ]
    render(<JobList {...props} jobs={jobs} status="success" />)
    const rows = screen.getAllByRole('listitem')
    expect(rows).toHaveLength(5)
    for (const [index, label] of ['Queued', 'Running', 'Cancelled', 'Failed', 'Succeeded'].entries()) {
      expect(within(rows[index]).getByText(jobs[index].jobId)).toBeVisible()
      expect(within(rows[index]).getByText(label)).toBeVisible()
      expect(within(rows[index]).getByRole('button')).toHaveAccessibleDescription(new RegExp(label + ' Submitted'))
      expect(rows[index].querySelector('time')).toHaveAttribute('datetime', jobs[index].submittedAt)
    }
  })

  it('keeps the last successful snapshot usable with keyboard selection after a read failure', async () => {
    const user = userEvent.setup()
    const select = vi.fn()
    render(<JobList {...props} jobs={[queued, running]} status="stale" onSelect={select}
      selectedId={running.jobId} message="Network unavailable" />)
    expect(screen.getByRole('alert')).toHaveTextContent(/last available data.*Network unavailable/)
    expect(screen.getByRole('button', { pressed: true })).toHaveTextContent(running.jobId)
    await user.tab()
    await user.keyboard('{Enter}')
    expect(select).toHaveBeenCalledExactlyOnceWith(queued.jobId)
  })

  it('emits exact uppercase filters, undefined for all and numeric page sizes', async () => {
    const user = userEvent.setup()
    const status = vi.fn()
    const size = vi.fn()
    const filters = <JobFilters size={10} onStatus={status} onSize={size} />
    const { rerender } = render(filters)
    const select = screen.getByRole('combobox', { name: 'Status' })
    const rows = screen.getByRole('combobox', { name: 'Rows per page' })
    expect(within(select).getAllByRole('option').map(node => node.textContent))
      .toEqual(['All statuses', 'Queued', 'Running', 'Succeeded', 'Failed', 'Cancelled'])
    expect(within(rows).getAllByRole('option').map(node => node.textContent)).toEqual(['5', '10', '20', '32'])
    await user.selectOptions(select, 'FAILED')
    expect(status).toHaveBeenCalledWith('FAILED')
    rerender(<JobFilters status="FAILED" size={10} onStatus={status} onSize={size} />)
    await user.selectOptions(select, '')
    expect(status).toHaveBeenLastCalledWith(undefined)
    await user.selectOptions(rows, '32')
    expect(size).toHaveBeenCalledWith(32)
  })

  it('uses server navigation metadata and enforces first and last pages', async () => {
    const user = userEvent.setup()
    const onPage = vi.fn()
    const data = page([queued], { totalElements: 12, totalPages: 2, hasNext: true })
    const { rerender } = render(<JobPagination data={data} onPage={onPage} />)
    const prev = screen.getByRole('button', { name: 'Previous page' })
    const next = screen.getByRole('button', { name: 'Next page' })
    expect(prev).toBeDisabled()
    expect(screen.getByText('Page 1 of 2')).toBeVisible()
    await user.click(next)
    expect(onPage).toHaveBeenCalledWith(1)
    rerender(<JobPagination data={{ ...data, page: 1, hasNext: false }} onPage={onPage} />)
    expect(next).toBeDisabled()
    await user.click(prev)
    expect(onPage).toHaveBeenLastCalledWith(0)
    rerender(<JobPagination data={{ ...data, page: 31, totalPages: 33 }} onPage={onPage} />)
    expect(next).toBeDisabled()
    rerender(<JobPagination data={page()} onPage={onPage} />)
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument()
  })
})
