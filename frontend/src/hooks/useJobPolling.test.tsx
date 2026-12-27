// @vitest-environment jsdom

import '../test/setup'
import { StrictMode } from 'react'
import { act, cleanup, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AxiosError } from 'axios'
import * as api from '../api/jobApi'
import { AuthContext } from '../contexts/AuthContext'
import { accepted, cancelled, command, deferred, httpError, page, queued, running, session } from '../test/mocks/jobHandlers'
import type { JobPageResponse, JobStatusResponse } from '../types/jobs'
import { useJobs } from './useJobs'

let current = session
let hidden = false

beforeEach(() => {
  vi.useFakeTimers()
  vi.setSystemTime(new Date('2026-01-01T00:00:00Z'))
  current = session
  hidden = false
  vi.spyOn(document, 'hidden', 'get').mockImplementation(() => hidden)
})

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.restoreAllMocks()
})

async function advance(ms: number) {
  await act(async () => { await vi.advanceTimersByTimeAsync(ms) })
}

async function mount() {
  const hook = renderHook(useJobs, {
    wrapper: ({ children }) => (
      <StrictMode><AuthContext.Provider value={current}>{children}</AuthContext.Provider></StrictMode>
    ),
  })
  await advance(0)
  return hook
}

function visibility(value: boolean) {
  hidden = value
  document.dispatchEvent(new Event('visibilitychange'))
}

describe('page polling', () => {
  it('loads once in StrictMode and waits five seconds from completion, coalescing refreshes', async () => {
    const first = deferred<JobPageResponse>()
    const list = vi.spyOn(api, 'getJobs').mockReturnValueOnce(first.promise).mockResolvedValue(page())
    const { result } = await mount()
    expect(list).toHaveBeenCalledTimes(1)
    act(() => {
      result.current.refresh()
      result.current.refresh()
    })
    await advance(60_000)
    expect(list).toHaveBeenCalledTimes(1)
    await act(async () => first.resolve(page([running])))
    await advance(4999)
    expect(list).toHaveBeenCalledTimes(1)
    await advance(1)
    expect(list).toHaveBeenCalledTimes(2)
    await advance(60_000)
    expect(list).toHaveBeenCalledTimes(2)
  })

  it('polls filtered empty pages with active jobs elsewhere and stops at zero', async () => {
    const list = vi.spyOn(api, 'getJobs').mockResolvedValueOnce(page([], { activeCount: 2 }))
      .mockResolvedValueOnce(page([], { activeCount: 1 })).mockResolvedValue(page())
    const detail = vi.spyOn(api, 'getJob')
    await mount()
    await advance(60_000)
    expect(list).toHaveBeenCalledTimes(3)
    expect(detail).not.toHaveBeenCalled()
  })

  it('serializes necessary detail reads with list reads and never fans out per row', async () => {
    const wait = deferred<JobStatusResponse>()
    const detail = vi.spyOn(api, 'getJob').mockReturnValueOnce(wait.promise)
    const list = vi.spyOn(api, 'getJobs').mockResolvedValue(page([queued]))
    const { result } = await mount()
    act(() => result.current.selectJob(running.jobId))
    await advance(20_000)
    expect(list).toHaveBeenCalledTimes(2)
    expect(detail).toHaveBeenCalledTimes(1)
    await act(async () => wait.resolve(running))
    list.mockResolvedValue(page([queued, running]))
    await advance(10_000)
    expect(list).toHaveBeenCalledTimes(4)
    expect(detail).toHaveBeenCalledTimes(1)
  })

  it('pauses when hidden and resumes with one refresh', async () => {
    const list = vi.spyOn(api, 'getJobs').mockResolvedValue(page([queued]))
    const { result } = await mount()
    act(() => visibility(true))
    await advance(30_000)
    expect(list).toHaveBeenCalledTimes(1)
    await act(async () => {
      visibility(false)
      result.current.refresh()
    })
    expect(list).toHaveBeenCalledTimes(2)
    await advance(5_000)
    expect(list).toHaveBeenCalledTimes(3)
  })

  it('enforces shared POLL cooldown across page changes, visibility, refresh and successful mutation', async () => {
    const list = vi.spyOn(api, 'getJobs')
      .mockRejectedValueOnce(httpError(429, 'JOB_RATE_LIMIT_EXCEEDED', '10'))
      .mockResolvedValue(page([queued]))
    const submit = vi.spyOn(api, 'submitMatrixJob').mockResolvedValue(accepted)
    const { result } = await mount()
    expect(result.current.error).toMatchObject({ budget: 'POLL', retryAfterMs: 10000 })
    await act(async () => {
      result.current.refresh()
      result.current.setStatus('QUEUED')
      result.current.setPage(1)
      result.current.setSize(5)
      visibility(true)
      visibility(false)
      await result.current.actions.submit(command)
    })
    expect(submit).toHaveBeenCalledTimes(1)
    await advance(9999)
    expect(list).toHaveBeenCalledTimes(1)
    await advance(1)
    expect(list).toHaveBeenCalledTimes(2)
    expect(list.mock.calls[1][1]).toEqual({ page: 0, size: 5, status: 'QUEUED' })
    expect(result.current.selected).toEqual(queued)
  })

  it('honors a detail 429 for subsequent list requests too', async () => {
    const list = vi.spyOn(api, 'getJobs').mockResolvedValueOnce(page()).mockResolvedValueOnce(page())
      .mockResolvedValue(page([running]))
    vi.spyOn(api, 'getJob').mockRejectedValue(httpError(429, 'JOB_RATE_LIMIT_EXCEEDED', '7'))
    const { result } = await mount()
    await act(async () => result.current.selectJob(running.jobId))
    act(() => result.current.refresh())
    await advance(6999)
    expect(list).toHaveBeenCalledTimes(2)
    await advance(1)
    expect(list).toHaveBeenCalledTimes(3)
    expect(result.current.selected).toEqual(running)
  })

  it.each([['bad', 60000], ['0', 1000], ['3000000', 3_000_000_000]] as const)(
    'does not spin or wrap for Retry-After %s', async (value, delay) => {
      const list = vi.spyOn(api, 'getJobs').mockRejectedValueOnce(httpError(429, 'JOB_RATE_LIMIT_EXCEEDED', value))
        .mockResolvedValue(page())
      await mount()
      await advance(delay - 1)
      expect(list).toHaveBeenCalledTimes(1)
      await advance(1)
      expect(list).toHaveBeenCalledTimes(2)
    },
  )

  it.each([
    new AxiosError('', 'ERR_NETWORK'), new AxiosError('', 'ETIMEDOUT'), httpError(503, 'JOB_SERVICE_UNAVAILABLE'),
  ])('bounds transient recovery to three attempts', async error => {
    const list = vi.spyOn(api, 'getJobs').mockRejectedValue(error)
    await mount()
    for (const [index, delay] of [5000, 10000, 20000].entries()) {
      await advance(delay - 1)
      expect(list).toHaveBeenCalledTimes(index + 1)
      await advance(1)
      expect(list).toHaveBeenCalledTimes(index + 2)
    }
    await advance(180_000)
    act(() => {
      visibility(true)
      visibility(false)
    })
    await advance(30_000)
    expect(list).toHaveBeenCalledTimes(4)
  })

  it('keeps the remaining backoff when returning to a visible page', async () => {
    const list = vi.spyOn(api, 'getJobs').mockRejectedValueOnce(new AxiosError())
      .mockResolvedValue(page())
    await mount()
    act(() => visibility(true))
    await advance(3000)
    act(() => visibility(false))
    await advance(1999)
    expect(list).toHaveBeenCalledTimes(1)
    await advance(1)
    expect(list).toHaveBeenCalledTimes(2)
  })

  it('reuses an off-page terminal selection until the shared expiry deadline', async () => {
    vi.spyOn(api, 'getJobs').mockResolvedValue(page([running]))
    const summary = { ...cancelled, expiresAt: new Date(Date.now() + 12000).toISOString() }
    const detail = vi.spyOn(api, 'getJob').mockResolvedValueOnce(summary)
      .mockRejectedValue(httpError(404, 'JOB_NOT_FOUND'))
    const { result } = await mount()
    await act(async () => result.current.selectJob(summary.jobId))
    await advance(11999)
    expect(detail).toHaveBeenCalledTimes(1)
    expect(result.current.selected).toEqual(summary)
    await advance(1)
    expect(detail).toHaveBeenCalledTimes(2)
    expect(result.current.selectedId).toBeNull()
  })

  it('resets retry backoff after a success', async () => {
    const error = httpError(503, 'JOB_SERVICE_UNAVAILABLE')
    const list = vi.spyOn(api, 'getJobs').mockRejectedValueOnce(error).mockResolvedValueOnce(page([queued]))
      .mockRejectedValueOnce(error).mockResolvedValue(page())
    await mount()
    await advance(15_000)
    expect(list).toHaveBeenCalledTimes(4)
  })

  it('schedules a single expiry across the page and avoids repeated unchanged expiry', async () => {
    const terminal = { ...cancelled, expiresAt: new Date(Date.now() + 2000).toISOString() }
    const list = vi.spyOn(api, 'getJobs').mockResolvedValue(page([terminal, { ...terminal, jobId: running.jobId }]))
    await mount()
    expect(vi.getTimerCount()).toBe(1)
    await advance(1999)
    expect(list).toHaveBeenCalledTimes(1)
    await advance(1)
    expect(list).toHaveBeenCalledTimes(2)
    await advance(120_000)
    expect(list).toHaveBeenCalledTimes(2)
    expect(vi.getTimerCount()).toBe(0)
  })

  it('limits clock skew reconciliation without deleting an overdue server snapshot', async () => {
    const overdue = { ...cancelled, expiresAt: new Date(Date.now() - 1).toISOString() }
    const list = vi.spyOn(api, 'getJobs').mockResolvedValue(page([overdue]))
    const { result } = await mount()
    await advance(120_000)
    expect(list).toHaveBeenCalledTimes(2)
    expect(result.current.data?.jobs).toEqual([overdue])
  })

  it('halts on a 401 even if visibility changes', async () => {
    const list = vi.spyOn(api, 'getJobs').mockRejectedValue(httpError(401, 'UNAUTHORIZED'))
    const { result } = await mount()
    act(() => {
      visibility(true)
      visibility(false)
      result.current.refresh()
    })
    await advance(60_000)
    expect(list).toHaveBeenCalledTimes(1)
  })

  it.each(['unmount', 'logout'])('aborts and never restarts after %s', async kind => {
    const pending = deferred<JobPageResponse>()
    const list = vi.spyOn(api, 'getJobs').mockResolvedValueOnce(page([queued])).mockReturnValue(pending.promise)
    const { unmount, rerender } = await mount()
    await advance(5000)
    if (kind === 'unmount') unmount()
    else {
      current = { ...session, isAuthenticated: false, accessToken: null, user: null }
      rerender()
    }
    expect(list.mock.calls[1][2]?.aborted).toBe(true)
    await act(async () => pending.resolve(page([queued])))
    await advance(60_000)
    expect(list).toHaveBeenCalledTimes(2)
    expect(vi.getTimerCount()).toBe(0)
  })
})
