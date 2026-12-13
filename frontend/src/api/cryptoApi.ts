import apiClient from './client'

import type {
  EncryptRequest,
  EncryptResponse,
  DecryptRequest,
  DecryptResponse,
  OperationHistoryParams,
  OperationHistoryResponse,
  OperationStatisticsResponse,
} from '../types/crypto'

export async function encrypt(
  request: EncryptRequest,
  accessToken: string,
  signal?: AbortSignal,
): Promise<EncryptResponse> {
  const response = await apiClient.post<EncryptResponse>(
    '/crypto/encrypt',
    request,
    {
      signal,
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
    },
  )

  return response.data
}

export async function decrypt(
  request: DecryptRequest,
  accessToken: string,
  signal?: AbortSignal,
): Promise<DecryptResponse> {
  const response = await apiClient.post<DecryptResponse>(
    '/crypto/decrypt',
    request,
    {
      signal,
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
    },
  )

  return response.data
}

export async function getOperationHistory(
    accessToken: string,
    params: OperationHistoryParams = {},
    signal?: AbortSignal,
  ): Promise<OperationHistoryResponse> {
    const response =
      await apiClient.get<OperationHistoryResponse>(
        '/crypto/operations',
        {
          params,
          signal,
          headers: {
            Authorization: `Bearer ${accessToken}`,
          },
        },
      )

    return response.data
  }

  export async function getOperationStatistics(
    accessToken: string,
    signal?: AbortSignal,
  ): Promise<OperationStatisticsResponse> {
    const response =
      await apiClient.get<OperationStatisticsResponse>(
        '/crypto/statistics',
        {
          signal,
          headers: {
            Authorization: `Bearer ${accessToken}`,
          },
        },
      )

    return response.data
  }