// @vitest-environment jsdom

import '../test/setup'
import { act, cleanup, renderHook } from '@testing-library/react'
import { AxiosError, CanceledError } from 'axios'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import * as api from '../api/jobApi'
import { AuthContext } from '../contexts/AuthContext'
import {
  accepted, cancelled, command, deferred, httpError, page, queued, running, session,
} from '../test/mocks/jobHandlers'
import type { CancelledJob, JobPageResponse, JobSubmissionResponse } from '../types/jobs'
import { useJobs } from './useJobs'

let current = session
async function mount() {
  const hook = renderHook(useJobs, {
    wrapper: ({ children }) => <AuthContext.Provider value={current}>{children}</AuthContext.Provider>,
  })
  await act(async () => {})
  return hook
}

beforeEach(() => {
  current = session
  vi.useFakeTimers()
  vi.spyOn(api, 'getJobs').mockResolvedValue(page([queued]))
  vi.spyOn(api, 'submitMatrixJob').mockResolvedValue(accepted)
  vi.spyOn(api, 'cancelQueuedJob').mockResolvedValue(cancelled)
})

afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.restoreAllMocks()
})

describe('job mutations', () => {
  it('exposes acceptance without guessing status and selects the accepted id', async () => {
    const { result } = await mount()
    const read = deferred<JobPageResponse>()
    vi.mocked(api.getJobs).mockReturnValueOnce(read.promise)
    await act(async () => { await result.current.actions.submit(command) })
    expect(result.current.actions.feedback).toEqual({ kind: 'accepted', response: accepted })
    expect(result.current.selectedId).toBe(accepted.jobId)
    expect(result.current.selected).toBeNull()
    await act(async () => read.resolve(page([queued])))
    expect(result.current.selected).toEqual(queued)
    expect(api.getJobs).toHaveBeenCalledTimes(2)
  })

  it('guards both mutations synchronously before the next render', async () => {
    const wait = deferred<JobSubmissionResponse>()
    vi.mocked(api.submitMatrixJob).mockReturnValue(wait.promise)
    const { result } = await mount()
    const actions = result.current.actions
    act(() => {
      void actions.submit(command)
      void actions.submit(command)
      void actions.cancel(queued.jobId)
    })
    expect(result.current.actions.pending).toBe('submit')
    expect(api.submitMatrixJob).toHaveBeenCalledTimes(1)
    expect(api.cancelQueuedJob).not.toHaveBeenCalled()
    await act(async () => wait.resolve(accepted))
    expect(result.current.actions.pending).toBeNull()
  })

  it('keeps a newer selection and the synchronous guard while a submission is pending', async () => {
    const wait = deferred<JobSubmissionResponse>()
    vi.mocked(api.submitMatrixJob).mockReturnValue(wait.promise)
    vi.mocked(api.getJobs).mockResolvedValue(page([running]))
    const { result } = await mount()
    act(() => { void result.current.actions.submit(command) })
    act(() => result.current.selectJob(running.jobId))
    act(() => { void result.current.actions.submit(command) })
    expect(api.submitMatrixJob).toHaveBeenCalledTimes(1)
    await act(async () => wait.resolve(accepted))
    expect(result.current.actions.feedback).toEqual({ kind: 'accepted', response: accepted })
    expect(result.current.selected).toEqual(running)
  })

  it('publishes only confirmed cancellation and rejects a stale GET', async () => {
    const { result } = await mount()
    const old = deferred<JobPageResponse>()
    const fresh = deferred<JobPageResponse>()
    const mutation = deferred<CancelledJob>()
    vi.mocked(api.getJobs).mockReturnValueOnce(old.promise).mockReturnValueOnce(fresh.promise)
    vi.mocked(api.cancelQueuedJob).mockReturnValue(mutation.promise)
    act(() => {
      result.current.selectJob(queued.jobId)
      result.current.refresh()
      void result.current.actions.cancel(queued.jobId)
      void result.current.actions.cancel(queued.jobId)
    })
    expect(api.cancelQueuedJob).toHaveBeenCalledTimes(1)
    expect(result.current.selected).toEqual(queued)
    expect(result.current.actions.pending).toBe('cancel')
    await act(async () => mutation.resolve(cancelled))
    expect(vi.mocked(api.getJobs).mock.calls[1][2]?.aborted).toBe(true)
    expect(result.current.selected).toEqual(cancelled)
    expect(result.current.actions.feedback).toEqual({ kind: 'cancelled', response: cancelled })
    await act(async () => fresh.resolve(page([cancelled])))
    await act(async () => old.resolve(page([queued])))
    expect(result.current.selected).toEqual(cancelled)
    expect(result.current.activeCount).toBe(0)
    expect(result.current.data?.jobs).toEqual([cancelled])
  })

  it('refetches actual state on a conflict and never replays cancellation', async () => {
    const { result } = await mount()
    const dispatched = { ...running, jobId: queued.jobId }
    vi.mocked(api.cancelQueuedJob).mockRejectedValue(httpError(409, 'JOB_NOT_CANCELLABLE'))
    vi.mocked(api.getJobs).mockResolvedValue(page([dispatched]))
    act(() => result.current.selectJob(queued.jobId))
    await act(async () => { await result.current.actions.cancel(queued.jobId) })
    expect(result.current.actions.feedback).toMatchObject({
      kind: 'error', error: { code: 'JOB_NOT_CANCELLABLE' },
    })
    expect(result.current.selected).toEqual(dispatched)
    expect(api.cancelQueuedJob).toHaveBeenCalledTimes(1)
  })

  it.each(['submit', 'cancel'])('shares %s cooldown across writes but not reads', async op => {
    const { result } = await mount()
    const limit = httpError(429, 'JOB_RATE_LIMIT_EXCEEDED', '12')
    if (op === 'submit') vi.mocked(api.submitMatrixJob).mockRejectedValueOnce(limit)
    else vi.mocked(api.cancelQueuedJob).mockRejectedValueOnce(limit)
    await act(async () => {
      if (op === 'submit') await result.current.actions.submit(command)
      else await result.current.actions.cancel(queued.jobId)
    })
    expect(result.current.actions.coolingDown).toBe(true)
    await act(async () => {
      await vi.advanceTimersByTimeAsync(11999)
      await result.current.actions.cancel(queued.jobId)
      await result.current.actions.submit(command)
    })
    expect(vi.mocked(api.cancelQueuedJob).mock.calls.length +
      vi.mocked(api.submitMatrixJob).mock.calls.length).toBe(1)
    expect(api.getJobs).toHaveBeenCalledTimes(3)
    await act(async () => { await vi.advanceTimersByTimeAsync(1) })
    expect(result.current.actions.coolingDown).toBe(false)
    await act(async () => { await result.current.actions.submit(command) })
    expect(result.current.actions.feedback?.kind).toBe('accepted')
  })

  it.each(['JOB_ACTIVE_LIMIT_EXCEEDED', 'JOB_RETAINED_LIMIT_EXCEEDED'])(
    'does not block cancellation after %s', async code => {
      const { result } = await mount()
      vi.mocked(api.submitMatrixJob).mockRejectedValue(httpError(429, code))
      await act(async () => { await result.current.actions.submit(command) })
      expect(result.current.actions.coolingDown).toBe(false)
      expect(result.current.actions.feedback).toMatchObject({ error: { code, kind: 'quota' } })
      vi.mocked(api.getJobs).mockResolvedValue(page([cancelled]))
      await act(async () => { await result.current.actions.cancel(queued.jobId) })
      expect(api.cancelQueuedJob).toHaveBeenCalledTimes(1)
    },
  )

  it.each(['ERR_NETWORK', 'ETIMEDOUT', 'ECONNABORTED'])('reconciles uncertain %s once without resubmitting', async code => {
    const { result } = await mount()
    vi.mocked(api.submitMatrixJob).mockRejectedValue(new AxiosError('', code))
    vi.mocked(api.getJobs).mockResolvedValue(page())
    await act(async () => { await result.current.actions.submit(command) })
    expect(result.current.actions.feedback).toMatchObject({
      uncertain: true, error: { message: expect.stringContaining('may have accepted') },
    })
    await act(async () => { await vi.advanceTimersByTimeAsync(120_000) })
    expect(api.getJobs).toHaveBeenCalledTimes(2)
    expect(api.submitMatrixJob).toHaveBeenCalledTimes(1)
  })

  it('does not report an aborted client request as confirmed cancellation', async () => {
    const { result } = await mount()
    vi.mocked(api.cancelQueuedJob).mockRejectedValue(new CanceledError())
    await act(async () => { await result.current.actions.cancel(queued.jobId) })
    expect(result.current.actions.feedback).toMatchObject({ kind: 'error', uncertain: true })
    expect(result.current.data?.jobs).toEqual([queued])
    expect(api.cancelQueuedJob).toHaveBeenCalledTimes(1)
  })

  it.each(['switch', 'unmount'])('aborts and ignores delayed mutation on %s', async operation => {
    const wait = deferred<JobSubmissionResponse>()
    vi.mocked(api.submitMatrixJob).mockReturnValue(wait.promise)
    const { result, rerender, unmount } = await mount()
    act(() => { void result.current.actions.submit(command) })
    if (operation === 'unmount') unmount()
    else {
      current = { ...session, accessToken: 'replacement-session' }
      rerender()
    }
    expect(vi.mocked(api.submitMatrixJob).mock.calls[0][2]?.aborted).toBe(true)
    await act(async () => wait.resolve(accepted))
    if (operation === 'switch') {
      expect(result.current.actions.pending).toBeNull()
      expect(result.current.actions.feedback).toBeNull()
      expect(result.current.selectedId).toBeNull()
    }
    expect(api.getJobs).toHaveBeenCalledTimes(operation === 'switch' ? 2 : 1)
  })
})
