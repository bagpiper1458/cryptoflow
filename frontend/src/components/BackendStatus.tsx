import { useEffect, useState } from 'react'

import {
  CheckCircle2,
  LoaderCircle,
  AlertCircle,
  RefreshCw,
} from 'lucide-react'

import { getStatus } from '../api/statusApi'
import { normalizeApiError } from '../api/errors'

type ConnectionStatus = 'loading' | 'online' | 'offline'

export default function BackendStatus() {
  const [status, setStatus] =
    useState<ConnectionStatus>('loading')

  const [message, setMessage] =
    useState('Connecting to backend...')

  const [attempt, setAttempt] = useState(0)

  useEffect(() => {
    const controller = new AbortController()

    getStatus(controller.signal)
      .then((response) => {
        if (controller.signal.aborted) {
          return
        }

        if (
          response.application === 'CryptoFlow' &&
          response.status === 'UP'
        ) {
          setStatus('online')
          setMessage('Backend connected')
        } else {
          setStatus('offline')
          setMessage('Unexpected backend status')
        }
      })
      .catch((error: unknown) => {
        if (controller.signal.aborted) {
          return
        }

        const apiError = normalizeApiError(error)

        setStatus('offline')
        setMessage(apiError.message)
      })

    return () => controller.abort()
  }, [attempt])

  function retry() {
    setStatus('loading')
    setMessage('Connecting to backend...')
    setAttempt((previous) => previous + 1)
  }

  return (
    <div
      role="status"
      aria-live="polite"
      className="mx-auto mt-8 flex w-fit flex-wrap
        items-center justify-center gap-3 rounded-lg
        border border-border bg-surface px-4 py-3 text-sm"
    >
      {status === 'loading' && (
        <LoaderCircle
          className="size-4 animate-spin text-primary"
        />
      )}

      {status === 'online' && (
        <CheckCircle2 className="size-4 text-success" />
      )}

      {status === 'offline' && (
        <AlertCircle className="size-4 text-danger" />
      )}

      <span>{message}</span>

      <button
        type="button"
        onClick={retry}
        disabled={status === 'loading'}
        aria-label="Refresh backend status"
        title="Refresh backend status"
        className="rounded-md p-1.5 text-muted
          hover:bg-surface-hover hover:text-foreground
          disabled:opacity-50"
      >
        <RefreshCw className="size-4" />
      </button>
    </div>
  )
}