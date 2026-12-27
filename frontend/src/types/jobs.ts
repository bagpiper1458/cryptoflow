export const jobStatuses = ['QUEUED', 'RUNNING', 'SUCCEEDED', 'FAILED', 'CANCELLED'] as const
export const matrixTypes = ['TOEPLITZ', 'CIRCULANT'] as const
export const dimensions = [64, 128, 256, 512] as const
export const fixtures = ['STANDARD_1', 'IDENTITY'] as const

export type JobStatus = typeof jobStatuses[number]

export interface MatrixJobRequest {
  matrixType: typeof matrixTypes[number]
  dimension: typeof dimensions[number]
  vectorCount: number // Integer in [1, 256], checked before submission.
  fixtureId: typeof fixtures[number]
}

export interface JobSubmissionResponse {
  jobId: string
  jobType: 'MATRIX_VERIFICATION'
}

export interface JobVerificationResult {
  matrixType: MatrixJobRequest['matrixType']
  dimension: MatrixJobRequest['dimension']
  vectorsVerified: number
  allMatched: boolean
}

export interface JobFailure {
  code: 'QUEUE_TIMEOUT' | 'EXECUTION_TIMEOUT' | 'EXECUTION_FAILED'
  message: string
}

interface Terminal {
  completedAt: string
  expiresAt: string
}

type Active = { completedAt?: never; expiresAt?: never }
type NoOutcome = { result?: never; error?: never }

export type JobStatusResponse = JobSubmissionResponse & { submittedAt: string } & (
  | (Active & NoOutcome & { status: 'QUEUED'; startedAt?: never })
  | (Active & NoOutcome & { status: 'RUNNING'; startedAt: string })
  | (Terminal & { status: 'SUCCEEDED'; startedAt: string; result: JobVerificationResult; error?: never })
  | (Terminal & { status: 'FAILED'; startedAt?: string; result?: never; error: JobFailure })
  | (Terminal & NoOutcome & { status: 'CANCELLED'; startedAt?: string })
)

export type CancelledJob = Extract<JobStatusResponse, { status: 'CANCELLED' }>

export interface JobListQuery {
  page?: number
  size?: number
  status?: JobStatus
}

export interface JobPageResponse {
  jobs: JobStatusResponse[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
  /** Includes active jobs outside the current page and filter. */
  activeCount: number
}
