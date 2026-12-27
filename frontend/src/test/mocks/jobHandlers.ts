import { http, HttpResponse } from 'msw/http'
import { API_BASE_URL, TEST_ACCESS_TOKEN, TEST_USER } from './handlers'
import type { AuthContextValue } from '../../contexts/AuthContext'
import type {
  CancelledJob, JobPageResponse, JobStatusResponse, JobSubmissionResponse, MatrixJobRequest,
} from '../../types/jobs'

export const jobsUrl = API_BASE_URL + '/jobs'
export const session: AuthContextValue = {
  accessToken: TEST_ACCESS_TOKEN, user: TEST_USER, isAuthenticated: true,
  expiresAt: null, signIn: async () => {}, signOut: () => {},
}

export const command: MatrixJobRequest = {
  matrixType: 'TOEPLITZ', dimension: 64, vectorCount: 4, fixtureId: 'STANDARD_1',
}
export const accepted: JobSubmissionResponse = {
  jobId: '10000000-0000-4000-8000-000000000001', jobType: 'MATRIX_VERIFICATION',
}
export const queued: JobStatusResponse = {
  ...accepted, submittedAt: '2026-01-01T00:00:00Z', status: 'QUEUED',
}
export const running: JobStatusResponse = {
  ...queued, jobId: '10000000-0000-4000-8000-000000000002',
  status: 'RUNNING', startedAt: '2026-01-01T00:00:01Z',
}
export const cancelled: CancelledJob = {
  ...queued, status: 'CANCELLED',
  completedAt: '2026-01-01T00:00:02Z', expiresAt: '2026-01-01T00:05:02Z',
}

export function page(jobs: JobStatusResponse[] = [], patch: Partial<JobPageResponse> = {}): JobPageResponse {
  return {
    jobs, page: 0, size: 10, totalElements: jobs.length,
    totalPages: Math.ceil(jobs.length / 10), hasNext: false,
    activeCount: jobs.filter(job => !job.completedAt).length,
    ...patch,
  }
}

export const jobHandlers = [
  http.post(jobsUrl + '/matrix', () => HttpResponse.json(accepted, {
    status: 202, headers: { Location: '/api/v1/jobs/' + accepted.jobId },
  })),
  http.get(jobsUrl, () => HttpResponse.json(page([queued]))),
  http.get(jobsUrl + '/:id', () => HttpResponse.json(running)),
  http.post(jobsUrl + '/:id/cancel', () => HttpResponse.json(cancelled)),
]

export function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (error: unknown) => void
  const promise = new Promise<T>((success, failure) => {
    resolve = success
    reject = failure
  })
  return { promise, resolve, reject }
}

export function httpError(status: number, code: string, retryAfter?: string) {
  return {
    isAxiosError: true,
    response: {
      status, data: { code, message: 'Do not display arbitrary response text.' },
      headers: retryAfter === undefined ? {} : { 'retry-after': retryAfter },
    },
  }
}
