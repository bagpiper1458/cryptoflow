import { useEffect, useState } from 'react'

import {
  getOperationHistory,
  getOperationStatistics,
} from '../api/cryptoApi'

import { normalizeApiError } from '../api/errors'

import type {
  OperationHistoryResponse,
  OperationStatisticsResponse,
} from '../types/crypto'

export const MAX_PAGE_INDEX = 10_000

export const PAGE_SIZES = [5, 10, 20, 50, 100] as const

export const DEFAULT_PAGE_SIZE = 5

type LoadState<T> =
  | { status: 'loading' }
  | { status: 'success'; data: T }
  | { status: 'error'; message: string }

type RequestState<T> = {
  requestKey: string
  state: LoadState<T>
}

export function useOperationHistory(
  accessToken: string,
  page: number,
  size: number,
) {
  const [revision, setRevision] = useState(0)

  const [historyRequest, setHistoryRequest] =
    useState<RequestState<OperationHistoryResponse> | null>(
      null,
    )

  const [statisticsRequest, setStatisticsRequest] =
    useState<RequestState<OperationStatisticsResponse> | null>(
      null,
    )

  const historyKey = `${page}:${size}:${revision}`

  const statisticsKey = String(revision)

  const historyState: LoadState<OperationHistoryResponse> =
    historyRequest?.requestKey === historyKey
      ? historyRequest.state
      : { status: 'loading' }

  const statisticsState: LoadState<OperationStatisticsResponse> =
    statisticsRequest?.requestKey === statisticsKey
      ? statisticsRequest.state
      : { status: 'loading' }

  useEffect(() => {
    const controller = new AbortController()

    async function loadHistory() {
      try {
        const data = await getOperationHistory(
          accessToken,
          { page, size },
          controller.signal,
        )

        if (!controller.signal.aborted) {
          setHistoryRequest({
            requestKey: historyKey,
            state: {
              status: 'success',
              data,
            },
          })
        }
      } catch (error: unknown) {
        if (!controller.signal.aborted) {
          setHistoryRequest({
            requestKey: historyKey,
            state: {
              status: 'error',
              message: normalizeApiError(error).message,
            },
          })
        }
      }
    }

    void loadHistory()

    return () => controller.abort()
  }, [accessToken, page, size, historyKey])

  useEffect(() => {
    const controller = new AbortController()

    async function loadStatistics() {
      try {
        const data = await getOperationStatistics(
          accessToken,
          controller.signal,
        )

        if (!controller.signal.aborted) {
          setStatisticsRequest({
            requestKey: statisticsKey,
            state: {
              status: 'success',
              data,
            },
          })
        }
      } catch (error: unknown) {
        if (!controller.signal.aborted) {
          setStatisticsRequest({
            requestKey: statisticsKey,
            state: {
              status: 'error',
              message: normalizeApiError(error).message,
            },
          })
        }
      }
    }

    void loadStatistics()

    return () => controller.abort()
  }, [accessToken, statisticsKey])

  function refresh() {
    setRevision((previous) => previous + 1)
  }

  return {
    historyState,
    statisticsState,
    refresh,
  }
}