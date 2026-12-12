import apiClient from './client'

import type { StatusResponse } from '../types/api'

export async function getStatus(
  signal?: AbortSignal,
): Promise<StatusResponse> {
  const response = await apiClient.get<StatusResponse>(
    '/status',
    { signal },
  )

  return response.data
}