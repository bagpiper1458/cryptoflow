// @vitest-environment jsdom

import '../test/setup'
import { beforeEach, describe, expect, it, vi, afterEach } from 'vitest'
import { http, HttpResponse } from 'msw/http'
import { server } from '../test/mocks/server'
import {
  accepted, cancelled, command, jobHandlers, jobsUrl, page, queued, running,
} from '../test/mocks/jobHandlers'
import { TEST_ACCESS_TOKEN as token } from '../test/mocks/handlers'
import { cancelQueuedJob, getJob, getJobs, submitMatrixJob } from './jobApi'
import apiClient from './client'

beforeEach(() => server.use(...jobHandlers))
afterEach(() => vi.restoreAllMocks())

describe('job HTTP contracts', () => {
  it('sends exactly four JSON fields and preserves the status-free 202 response', async () => {
    const received = vi.fn()
    server.use(http.post(jobsUrl + '/matrix', async ({ request }) => {
      received(request.url, request.headers.get('authorization') === `Bearer ${token}`, await request.json())
      return HttpResponse.json(accepted, { status: 202 })
    }))
    const input = { ...command, ownerId: 12, workers: 2 }
    const result = await submitMatrixJob(input, token)
    expect(received).toHaveBeenCalledWith(jobsUrl + '/matrix', true, command)
    expect(result).toEqual(accepted)
    expect(result).not.toHaveProperty('status')
  })

  it('sends only canonical page, size and optional uppercase status', async () => {
    const received = vi.fn()
    server.use(http.get(jobsUrl, ({ request }) => {
      received(request.url, request.headers.get('authorization') === `Bearer ${token}`)
      return HttpResponse.json(page([queued]))
    }))
    expect(await getJobs(token)).toEqual(page([queued]))
    const params = { page: 31, size: 32, status: 'FAILED' as const, ownerId: 2 }
    await getJobs(token, params)
    expect(received.mock.calls).toEqual([
      [jobsUrl + '?page=0&size=10', true],
      [jobsUrl + '?page=31&size=32&status=FAILED', true],
    ])
  })

  it('reads a single snapshot with no query and permits a completed mismatch', async () => {
    const snapshot = {
      ...cancelled, startedAt: running.startedAt, status: 'SUCCEEDED',
      result: { matrixType: 'CIRCULANT', dimension: 512, vectorsVerified: 256, allMatched: false },
    }
    const received = vi.fn()
    server.use(http.get(jobsUrl + '/:id', ({ request }) => {
      received(request.url, request.headers.get('authorization') === `Bearer ${token}`)
      return HttpResponse.json(snapshot)
    }))
    expect(await getJob(queued.jobId, token)).toEqual(snapshot)
    expect(received).toHaveBeenCalledWith(jobsUrl + '/' + queued.jobId, true)
  })

  it('posts no bytes, query or media type and preserves a shutdown start time', async () => {
    const snapshot = { ...cancelled, startedAt: running.startedAt }
    const received = vi.fn()
    server.use(http.post(jobsUrl + '/:id/cancel', async ({ request }) => {
      received(request.url, request.headers.get('authorization') === `Bearer ${token}`,
        request.headers.get('content-type'), (await request.arrayBuffer()).byteLength)
      return HttpResponse.json(snapshot)
    }))
    expect(await cancelQueuedJob(queued.jobId, token)).toEqual(snapshot)
    expect(received).toHaveBeenCalledWith(jobsUrl + '/' + queued.jobId + '/cancel', true, null, 0)
  })

  it('keeps a FAILED job in the normal detail response', async () => {
    const failure = { ...cancelled, status: 'FAILED', error: { code: 'QUEUE_TIMEOUT', message: 'Expired.' } }
    server.use(http.get(jobsUrl + '/:id', () => HttpResponse.json(failure)))
    expect(await getJob(queued.jobId, token)).toEqual(failure)
  })

  it.each([
    { page: -1 }, { page: 32 }, { page: 0.2 }, { size: 0 }, { size: 33 }, { size: NaN },
  ])('rejects invalid paging %o', async query => {
    await expect(getJobs(token, query)).rejects.toThrow(RangeError)
  })

  it.each([0, 257, 1.2])('rejects invalid vector count %i', async vectorCount => {
    await expect(submitMatrixJob({ ...command, vectorCount }, token)).rejects.toThrow(RangeError)
  })

  it('does not allow path or query injection through job IDs', async () => {
    await expect(getJob('../jobs', token)).rejects.toThrow(RangeError)
    await expect(cancelQueuedJob(queued.jobId + '?owner=1', token)).rejects.toThrow(RangeError)
  })

  it('propagates the exact signal on all four requests', async () => {
    const controller = new AbortController()
    const observed: boolean[] = []
    const id = apiClient.interceptors.request.use(config => {
      observed.push(config.signal === controller.signal)
      return config
    })
    try {
      const { signal } = controller
      await submitMatrixJob(command, token, signal)
      await getJobs(token, {}, signal)
      await getJob(running.jobId, token, signal)
      await cancelQueuedJob(queued.jobId, token, signal)
      expect(observed).toEqual([true, true, true, true])
      controller.abort()
      await expect(getJobs(token, {}, signal)).rejects.toMatchObject({ code: 'ERR_CANCELED' })
    } finally {
      apiClient.interceptors.request.eject(id)
    }
  })
})
