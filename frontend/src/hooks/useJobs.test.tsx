// @vitest-environment jsdom

import '../test/setup'
import { act, renderHook, waitFor } from '@testing-library/react'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { http, HttpResponse } from 'msw/http'
import { server } from '../test/mocks/server'
import {
  cancelled, deferred, httpError, jobHandlers, jobsUrl, page, queued, running, session,
} from '../test/mocks/jobHandlers'
import { TEST_PASSWORD, TEST_USER, TEST_USERNAME } from '../test/mocks/handlers'
import { AuthContext } from '../contexts/AuthContext'
import AuthProvider from '../contexts/AuthProvider'
import * as api from '../api/jobApi'
import { useAuth } from './useAuth'
import { useJobs } from './useJobs'
import type { JobPageResponse, JobStatusResponse } from '../types/jobs'

function mount() {
  return renderHook(useJobs, {
    wrapper: ({ children }) => <AuthContext.Provider value={session}>{children}</AuthContext.Provider>,
  })
}

afterEach(() => vi.restoreAllMocks())

describe('owned job snapshots', () => {
  it('shows initial loading and an empty result with owner-wide activity', async () => {
    const pending = deferred<JobPageResponse>()
    vi.spyOn(api, 'getJobs').mockReturnValue(pending.promise)
    const { result } = mount()
    expect(result.current.status).toBe('loading')
    await act(async () => pending.resolve(page([], { activeCount: 2 })))
    expect(result.current.status).toBe('empty')
    expect(result.current.activeCount).toBe(2)
  })

  it('uses server pagination and resets page for status and size changes', async () => {
    const requests: string[] = []
    server.use(http.get(jobsUrl, ({ request }) => {
      const url = new URL(request.url)
      requests.push(url.search)
      const index = Number(url.searchParams.get('page'))
      return HttpResponse.json(page([queued], { page: index, totalPages: 3, totalElements: 21 }))
    }))
    const { result } = mount()
    const loaded = () => waitFor(() => expect(result.current.status).toBe('success'))
    await loaded()
    act(() => result.current.setPage(2))
    await loaded()
    act(() => result.current.setStatus('QUEUED'))
    await loaded()
    act(() => result.current.setPage(1))
    await loaded()
    act(() => result.current.setSize(5))
    await loaded()
    act(() => result.current.setStatus())
    await loaded()
    expect(requests).toEqual([
      '?page=0&size=10', '?page=2&size=10', '?page=0&size=10&status=QUEUED',
      '?page=1&size=10&status=QUEUED', '?page=0&size=5&status=QUEUED', '?page=0&size=5',
    ])
  })

  it('corrects an expired last page once even when all jobs disappear', async () => {
    const list = vi.spyOn(api, 'getJobs').mockResolvedValue(page())
    const { result } = mount()
    await act(async () => {})
    await act(async () => result.current.setPage(31))
    expect(list.mock.calls.map(call => call[1]?.page)).toEqual([0, 31, 0])
    expect(result.current.query.page).toBe(0)
    expect(result.current.status).toBe('empty')
  })

  it('selects from a list snapshot and fetches only the missing selection', async () => {
    server.use(...jobHandlers)
    const detail = vi.spyOn(api, 'getJob')
    const { result } = mount()
    await waitFor(() => expect(result.current.data?.jobs).toEqual([queued]))
    act(() => result.current.selectJob(queued.jobId))
    expect(result.current.selected).toEqual(queued)
    expect(detail).not.toHaveBeenCalled()
    act(() => result.current.selectJob(running.jobId))
    await waitFor(() => expect(result.current.selected).toEqual(running))
    expect(detail).toHaveBeenCalledTimes(1)
    act(() => result.current.selectJob(null))
    expect(result.current.selected).toBeNull()
  })

  it('keeps off-page selections until a confirmed 404 and then reconciles once', async () => {
    const list = vi.spyOn(api, 'getJobs').mockResolvedValue(page([queued]))
    const detail = vi.spyOn(api, 'getJob').mockResolvedValueOnce(running)
      .mockRejectedValueOnce(httpError(404, 'JOB_NOT_FOUND'))
    const { result } = mount()
    await act(async () => {})
    await act(async () => result.current.selectJob(running.jobId))
    expect(result.current.selected).toEqual(running)
    await act(async () => result.current.refresh())
    expect(result.current.selectedId).toBeNull()
    expect(result.current.selected).toBeNull()
    expect(result.current.error).toBeNull()
    expect(detail).toHaveBeenCalledTimes(2)
    expect(list).toHaveBeenCalledTimes(4)
  })

  it('preserves the last successful data on a recoverable error', async () => {
    vi.spyOn(api, 'getJobs').mockRejectedValueOnce(httpError(503, 'JOB_SERVICE_UNAVAILABLE'))
      .mockResolvedValueOnce(page([queued])).mockRejectedValueOnce(httpError(503, 'JOB_SERVICE_UNAVAILABLE'))
    const { result } = mount()
    await act(async () => {})
    expect(result.current.status).toBe('error')
    await act(async () => result.current.refresh())
    expect(result.current.status).toBe('success')
    await act(async () => result.current.refresh())
    expect(result.current.status).toBe('stale')
    expect(result.current.data).toEqual(page([queued]))
    expect(result.current.error?.status).toBe(503)
  })

  it('ignores late pages and filters even when the adapter ignores abort', async () => {
    const first = deferred<JobPageResponse>()
    const second = deferred<JobPageResponse>()
    const list = vi.spyOn(api, 'getJobs').mockReturnValueOnce(first.promise)
      .mockReturnValueOnce(second.promise).mockResolvedValue(page([running]))
    const { result } = mount()
    await act(async () => {})
    act(() => result.current.setPage(1))
    await act(async () => result.current.setStatus('RUNNING'))
    expect(list.mock.calls.slice(0, 2).every(call => call[2]?.aborted)).toBe(true)
    await act(async () => {
      second.resolve(page([queued]))
      first.resolve(page([cancelled]))
    })
    expect(result.current.query.status).toBe('RUNNING')
    expect(result.current.data).toEqual(page([running]))
  })

  it('cannot replace a newer selection with a delayed detail response', async () => {
    const old = deferred<JobStatusResponse>()
    vi.spyOn(api, 'getJobs').mockResolvedValue(page([queued]))
    const detail = vi.spyOn(api, 'getJob').mockReturnValue(old.promise)
    const { result } = mount()
    await act(async () => {})
    await act(async () => result.current.selectJob(running.jobId))
    await act(async () => result.current.selectJob(queued.jobId))
    expect(detail.mock.calls[0][2]?.aborted).toBe(true)
    await act(async () => old.resolve(running))
    expect(result.current.selected).toEqual(queued)
  })

  it.each(['token', 'owner', 'logout'])('hides data immediately on %s change', async kind => {
    let current = session
    const old = deferred<JobPageResponse>()
    const next = deferred<JobPageResponse>()
    const list = vi.spyOn(api, 'getJobs').mockResolvedValueOnce(page([queued]))
      .mockReturnValueOnce(old.promise).mockReturnValue(next.promise)
    const { result, rerender } = renderHook(useJobs, {
      wrapper: ({ children }) => <AuthContext.Provider value={current}>{children}</AuthContext.Provider>,
    })
    await act(async () => {})
    act(() => result.current.selectJob(queued.jobId))
    act(() => result.current.refresh())
    current = kind === 'logout' ? { ...session, accessToken: null, user: null, isAuthenticated: false }
      : kind === 'token' ? { ...session, accessToken: 'new-session' }
      : { ...session, user: { ...TEST_USER, id: TEST_USER.id + 1 } }
    rerender()
    expect(result.current.data).toBeNull()
    expect(result.current.selected).toBeNull()
    expect(list.mock.calls[1][2]?.aborted).toBe(true)
    await act(async () => old.resolve(page([queued])))
    expect(result.current.data).toBeNull()
    expect(list).toHaveBeenCalledTimes(kind === 'logout' ? 2 : 3)
    expect(result.current.status).toBe(kind === 'logout' ? 'idle' : 'loading')
  })

  it('lets the real AuthProvider clear a matching session on 401', async () => {
    const denied = vi.fn()
    server.use(http.get(jobsUrl, () => {
      denied()
      return HttpResponse.json({ code: 'UNAUTHORIZED', message: 'Expired.' }, { status: 401 })
    }))
    const { result } = renderHook(() => ({ auth: useAuth(), jobs: useJobs() }), { wrapper: AuthProvider })
    await act(async () => result.current.auth.signIn({ username: TEST_USERNAME, password: TEST_PASSWORD }))
    await waitFor(() => expect(denied).toHaveBeenCalledTimes(1))
    await waitFor(() => expect(result.current.auth.isAuthenticated).toBe(false))
    expect(result.current.jobs.status).toBe('idle')
    expect(result.current.jobs.data).toBeNull()
  })
})
