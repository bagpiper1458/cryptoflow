import axios from 'axios'

import type { ApiError } from '../types/api'

export function normalizeApiError(error: unknown): ApiError {
  if (axios.isAxiosError(error)) {
    if (
      error.code === 'ECONNABORTED' ||
      error.code === 'ETIMEDOUT'
    ) {
      return {
        status: null,
        code: 'REQUEST_TIMEOUT',
        message: 'The request timed out. Please try again.',
      }
    }

    if (!error.response) {
      return {
        status: null,
        code: 'NETWORK_ERROR',
        message: 'Unable to connect to the backend.',
      }
    }

    const status = error.response.status
    const data: unknown = error.response.data

    if (
      typeof data === 'object' &&
      data !== null &&
      'code' in data &&
      'message' in data &&
      typeof data.code === 'string' &&
      typeof data.message === 'string'
    ) {
      return {
        status,
        code: data.code,
        message: data.message,
      }
    }

    return {
      status,
      code: 'HTTP_ERROR',
      message: `The request failed with HTTP status ${status}.`,
    }
  }

  return {
    status: null,
    code: 'UNKNOWN_ERROR',
    message: 'An unexpected error occurred.',
  }
}