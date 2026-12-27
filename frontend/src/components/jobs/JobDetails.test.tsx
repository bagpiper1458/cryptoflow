// @vitest-environment jsdom

import '../../test/setup'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'

import { queued, running, cancelled } from '../../test/mocks/jobHandlers'
import type { JobStatusResponse } from '../../types/jobs'
import JobDetails from './JobDetails'

const base = {
  selectedId: queued.jobId, unavailable: false, pending: null, coolingDown: false,
  onCancel: vi.fn(), onClose: vi.fn(),
}

describe('JobDetails', () => {
  it('distinguishes no selection, pending detail and unavailable detail', () => {
    const { rerender } = render(<JobDetails {...base} job={null} selectedId={null} />)
    expect(screen.getByText(/Select a job/)).toBeVisible()
    rerender(<JobDetails {...base} job={null} />)
    expect(screen.getByRole('status')).toHaveTextContent('Loading job details')
    rerender(<JobDetails {...base} job={null} unavailable />)
    expect(screen.getByRole('status')).toHaveTextContent('currently unavailable')
  })

  it('only asks to cancel an actual queued job and never changes its state locally', async () => {
    const user = userEvent.setup()
    const cancel = vi.fn()
    const close = vi.fn()
    const props = { ...base, job: queued, onCancel: cancel, onClose: close }
    const { rerender } = render(<JobDetails {...props} />)
    expect(screen.getByText(queued.jobId)).toBeVisible()
    expect(screen.queryByText('Started')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Cancel job' }))
    expect(cancel).toHaveBeenCalledExactlyOnceWith(queued.jobId)
    rerender(<JobDetails {...props} pending="cancel" />)
    expect(screen.getByRole('button', { name: /Cancelling/ })).toBeDisabled()
    expect(screen.getByText('Queued')).toBeVisible()
    rerender(<JobDetails {...props} pending="submit" />)
    expect(screen.getByRole('button', { name: 'Cancel job' })).toBeDisabled()
    rerender(<JobDetails {...props} coolingDown />)
    expect(screen.getByRole('button', { name: 'Cancel job' })).toBeDisabled()
    await user.click(screen.getByRole('button', { name: 'Close job details' }))
    expect(close).toHaveBeenCalledOnce()
  })

  it('shows only known timestamps for running jobs', () => {
    render(<JobDetails {...base} selectedId={running.jobId} job={running} />)
    expect(screen.getByText('Running')).toBeVisible()
    expect(screen.getByText('Started')).toBeVisible()
    expect(screen.queryByText('Completed')).not.toBeInTheDocument()
    expect(screen.queryByText('Expires')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cancel job' })).not.toBeInTheDocument()
  })

  it.each([true, false])('renders comparison outcome allMatched=%s as a completed verification', allMatched => {
    const job: JobStatusResponse = {
      ...cancelled, status: 'SUCCEEDED', startedAt: '2026-01-01T00:00:01Z',
      result: { matrixType: 'CIRCULANT', dimension: 512, vectorsVerified: 256, allMatched },
    }
    render(<JobDetails {...base} job={job} />)
    expect(screen.getByText('Succeeded')).toBeVisible()
    expect(screen.getByText(allMatched ? 'All comparisons matched' : 'Completed — Comparison mismatch')).toBeVisible()
    for (const text of ['CIRCULANT', '512', '256']) expect(screen.getByText(text)).toBeVisible()
    expect(screen.queryByText('Failed')).not.toBeInTheDocument()
    expect(screen.queryByText(/Fixture|benchmark|%/i)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cancel job' })).not.toBeInTheDocument()
  })

  it.each([
    ['QUEUE_TIMEOUT', /queue time limit/],
    ['EXECUTION_TIMEOUT', /execution time limit/],
    ['EXECUTION_FAILED', /could not be completed/],
  ] as const)('maps %s to a safe message', (code, message) => {
    render(<JobDetails {...base} job={{
      ...cancelled, status: 'FAILED', error: { code, message: 'Unexpected internal detail' },
    }} />)
    expect(screen.getByText('Failed')).toBeVisible()
    expect(screen.getByText(message)).toBeVisible()
    expect(screen.queryByText(/internal detail/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cancel job' })).not.toBeInTheDocument()
  })

  it.each([undefined, running.startedAt])('preserves cancellation timestamps with start=%s', startedAt => {
    const { container } = render(<JobDetails {...base} job={{ ...cancelled, startedAt }} />)
    expect(screen.getByText('Cancelled')).toBeVisible()
    expect(screen.queryByRole('button', { name: 'Cancel job' })).not.toBeInTheDocument()
    expect(Array.from(container.querySelectorAll('time'), time => time.dateTime))
      .toEqual([queued.submittedAt, startedAt, cancelled.completedAt, cancelled.expiresAt].filter(Boolean))
  })
})
