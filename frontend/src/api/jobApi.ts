import apiClient from './client'
import { dimensions, fixtures, jobStatuses, matrixTypes } from '../types/jobs'
import type {
  CancelledJob, JobListQuery, JobPageResponse, JobStatusResponse,
  JobSubmissionResponse, MatrixJobRequest,
} from '../types/jobs'

function authenticated(accessToken: string, signal?: AbortSignal) {
  return { signal, headers: { Authorization: `Bearer ${accessToken}` } }
}

function jobPath(id: string) {
  if (!/^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(id)) {
    throw new RangeError('Invalid job identifier.')
  }
  return `/jobs/${id}`
}

export function jobQuery({ page = 0, size = 10, status }: JobListQuery) {
  if (!Number.isInteger(page) || page < 0 || page > 31 ||
      !Number.isInteger(size) || size < 1 || size > 32 ||
      (status !== undefined && !jobStatuses.includes(status))) {
    throw new RangeError('Invalid job list query.')
  }
  return { page, size, status }
}

export async function submitMatrixJob(
  request: MatrixJobRequest, accessToken: string, signal?: AbortSignal,
) {
  const { matrixType, dimension, vectorCount, fixtureId } = request
  if (!matrixTypes.includes(matrixType) || !dimensions.includes(dimension) ||
      !fixtures.includes(fixtureId) || !Number.isInteger(vectorCount) ||
      vectorCount < 1 || vectorCount > 256) {
    throw new RangeError('Invalid matrix verification request.')
  }

  const response = await apiClient.post<JobSubmissionResponse>(
    '/jobs/matrix', { matrixType, dimension, vectorCount, fixtureId },
    authenticated(accessToken, signal),
  )
  return response.data
}

export async function getJobs(
  accessToken: string, query: JobListQuery = {}, signal?: AbortSignal,
) {
  const response = await apiClient.get<JobPageResponse>('/jobs', {
    ...authenticated(accessToken, signal),
    params: jobQuery(query),
  })
  return response.data
}

export async function getJob(jobId: string, accessToken: string, signal?: AbortSignal) {
  const response = await apiClient.get<JobStatusResponse>(
    jobPath(jobId), authenticated(accessToken, signal),
  )
  return response.data
}

export async function cancelQueuedJob(jobId: string, accessToken: string, signal?: AbortSignal) {
  const config = authenticated(accessToken, signal)
  const response = await apiClient.post<CancelledJob>(`${jobPath(jobId)}/cancel`, undefined, {
    ...config,
    headers: { ...config.headers, 'Content-Type': false },
  })
  return response.data
}
