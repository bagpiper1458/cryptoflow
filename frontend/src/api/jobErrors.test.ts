import { AxiosError, AxiosHeaders, CanceledError } from 'axios'
import { describe, expect, it } from 'vitest'
import { httpError } from '../test/mocks/jobHandlers'
import { jobError, retryAfterMs } from './jobErrors'

describe('job error policy', () => {
  it.each([undefined, null, '', '  ', '-1', '1.5', '+7', '7s', '1,2', '1e2'])(
    'waits a full window for an unusable header %s',
    value => expect(retryAfterMs(value)).toBe(60_000),
  )

  it('keeps valid seconds and fails closed on unrepresentable durations', () => {
    expect(retryAfterMs('0')).toBe(0)
    expect(retryAfterMs(' 007 ')).toBe(7000)
    expect(retryAfterMs('3000000')).toBe(3_000_000_000)
    expect(retryAfterMs('9'.repeat(400))).toBe(Infinity)
  })

  it.each(['POLL', 'SUBMIT'] as const)('attaches the correct %s budget to a rate limit', budget => {
    const error = httpError(429, 'JOB_RATE_LIMIT_EXCEEDED')
    const headers = new AxiosHeaders({ 'Retry-After': '12' })
    expect(jobError({ ...error, response: { ...error.response, headers } }, budget))
      .toMatchObject({ kind: 'rate', budget, retryAfterMs: 12000 })
  })

  it.each(['JOB_ACTIVE_LIMIT_EXCEEDED', 'JOB_RETAINED_LIMIT_EXCEEDED'])(
    'distinguishes %s from a cooldown', code => {
      const error = jobError(httpError(429, code), 'SUBMIT')
      expect(error).toMatchObject({ code, status: 429, kind: 'quota' })
      expect(error.retryAfterMs).toBeUndefined()
    },
  )

  it.each([
    [400, 'VALIDATION_FAILED'], [404, 'JOB_NOT_FOUND'], [409, 'JOB_NOT_CANCELLABLE'],
    [500, 'JOB_OPERATION_FAILED'], [503, 'JOB_SERVICE_UNAVAILABLE'],
  ] as const)('preserves status %i and code %s without reflecting arbitrary text', (status, code) => {
    const error = jobError(httpError(status, code), 'POLL')
    expect(error).toMatchObject({ status, code })
    expect(error.message).not.toContain('arbitrary')
  })

  it('distinguishes aborts, authentication, network, timeout and unknown failures', () => {
    expect(jobError(new CanceledError(), 'POLL').kind).toBe('aborted')
    expect(jobError(new DOMException('', 'AbortError'), 'POLL').kind).toBe('aborted')
    expect(jobError(httpError(401, 'UNAUTHORIZED'), 'POLL').kind).toBe('auth')
    expect(jobError(new AxiosError(), 'POLL').code).toBe('NETWORK_ERROR')
    expect(jobError(new AxiosError('', 'ECONNABORTED'), 'POLL').code).toBe('REQUEST_TIMEOUT')
    expect(jobError(new Error(), 'POLL').code).toBe('UNKNOWN_ERROR')
    expect(jobError(new RangeError(), 'SUBMIT').code).toBe('VALIDATION_FAILED')
  })
})
