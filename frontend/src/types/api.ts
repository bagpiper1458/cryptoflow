export interface StatusResponse {
  application: string
  status: string
}

export interface ApiErrorResponse {
  code: string
  message: string
}

export interface ApiError {
  status: number | null
  code: string
  message: string
}