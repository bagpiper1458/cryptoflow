import { useEffect, useState } from 'react'

import {
  getOperationHistory,
  getOperationStatistics,
} from '../api/cryptoApi'

import { normalizeApiError } from '../api/errors'

import type {
  OperationResponse,
  OperationStatisticsResponse,
} from '../types/crypto'

interface DashboardData {
  statistics: OperationStatisticsResponse
  recentOperations: OperationResponse[]
}

type DashboardState =
  | { status: 'loading' }
  | { status: 'success'; data: DashboardData }
  | { status: 'error'; message: string }

export function useDashboard(accessToken: string) {
  const [state, setState] = useState<DashboardState>({
    status: 'loading',
  })

  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()

    async function loadDashboard() {
      try {
        const [statistics, history] = await Promise.all([
          getOperationStatistics(
            accessToken,
            controller.signal,
          ),

          getOperationHistory(
            accessToken,
            {
              page: 0,
              size: 5,
            },
            controller.signal,
          ),
        ])

        if (controller.signal.aborted) {
          return
        }

        setState({
          status: 'success',
          data: {
            statistics,
            recentOperations: history.operations,
          },
        })
      } catch (error: unknown) {
        if (controller.signal.aborted) {
          return
        }

        const apiError = normalizeApiError(error)

        controller.abort()

        setState({
          status: 'error',
          message: apiError.message,
        })
      }
    }

    void loadDashboard()

    return () => controller.abort()
  }, [accessToken, attempt])

  function refresh() {
    setState({ status: 'loading' })
    setAttempt((previous) => previous + 1)
  }

  return {
    state,
    refresh,
  }
}