import axios, { AxiosHeaders } from 'axios'
import { normalizeApiError } from './errors'
import type { ApiError } from '../types/api'

const messages = {
  VALIDATION_FAILED: 'Check the job parameters.',
  JOB_NOT_FOUND: 'This job is no longer available.',
  JOB_NOT_CANCELLABLE: 'This job can no longer be cancelled. Refreshing its status.',
  JOB_RATE_LIMIT_EXCEEDED: 'Too many requests. Please wait before trying again.',
  JOB_ACTIVE_LIMIT_EXCEEDED: 'Wait for an active job to finish.',
  JOB_RETAINED_LIMIT_EXCEEDED: 'Wait for retained jobs to expire.',
  JOB_SERVICE_UNAVAILABLE: 'The job service is temporarily unavailable.',
  JOB_OPERATION_FAILED: 'The job request could not be completed.',
  UNAUTHORIZED: 'Your session has expired.',
  FORBIDDEN: 'Access denied.',
  NETWORK_ERROR: 'Unable to connect to the job service.',
  REQUEST_TIMEOUT: 'The job request timed out.',
}

export type JobBudget = 'POLL' | 'SUBMIT'
export interface JobError extends ApiError {
  kind: 'aborted' | 'rate' | 'quota' | 'transient' | 'auth' | 'failure'
  budget?: JobBudget
  retryAfterMs?: number
}

// The server sends delta-seconds. A malformed header costs a full window.
// For a valid but unrepresentable delay, fail closed instead of wrapping a timer.
export function retryAfterMs(value: unknown): number {
  if (typeof value !== 'string' || !/^\d+$/.test(value.trim())) return 60_000
  const ms = Number(value.trim()) * 1000
  return Number.isSafeInteger(ms) ? ms : Infinity
}

export function jobError(error: unknown, budget: JobBudget): JobError {
  if (axios.isCancel(error) || (error instanceof Error && error.name === 'AbortError')) {
    return { kind: 'aborted', status: null, code: 'ABORTED', message: 'Request aborted.' }
  }
  const { status, code } = error instanceof RangeError
    ? { status: null, code: 'VALIDATION_FAILED' }
    : normalizeApiError(error)
  const message = Object.hasOwn(messages, code)
    ? messages[code as keyof typeof messages]
    : 'Unable to complete the job request.'
  const base = { status, code, message }

  if (status === 401) return { ...base, kind: 'auth' }
  if (status === 429) {
    if (code === 'JOB_ACTIVE_LIMIT_EXCEEDED' || code === 'JOB_RETAINED_LIMIT_EXCEEDED') {
      return { ...base, kind: 'quota' }
    }
    const headers = axios.isAxiosError(error) ? error.response?.headers : undefined
    const value = headers instanceof AxiosHeaders
      ? headers.get('Retry-After')
      : Object.entries(headers ?? {}).find(([key]) => key.toLowerCase() === 'retry-after')?.[1]
    const delay = retryAfterMs(value)
    return { ...base, kind: 'rate', budget, retryAfterMs: delay }
  }
  if (status === 503 || code === 'NETWORK_ERROR' || code === 'REQUEST_TIMEOUT') {
    return { ...base, kind: 'transient' }
  }
  return { ...base, kind: 'failure' }
}

// Recheck a monotonic deadline after every timer slice, including early wake-ups.
export function afterDeadline(deadline: number, callback: () => void) {
  let timer: number | undefined
  function schedule() {
    const remaining = Math.ceil(deadline - performance.now())
    if (remaining <= 0) callback()
    else if (Number.isFinite(remaining)) {
      timer = window.setTimeout(schedule, Math.min(remaining, 2_147_483_647))
    }
  }
  schedule()
  return () => window.clearTimeout(timer)
}
