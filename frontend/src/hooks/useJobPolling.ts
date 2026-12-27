import { useLayoutEffect, useMemo } from 'react'
import { afterDeadline, jobError } from '../api/jobErrors'

interface Snapshot {
  activeCount: number
  expirations: number[]
}

type Read = (signal: AbortSignal) => Promise<Snapshot>
const INTERVAL = 5_000
const BACKOFF = [5_000, 10_000, 20_000]

// A single timer arbitrates normal polling, retries and the next visible expiry.
function createPolling(read: Read | null) {
  let mounted = false
  let stopped = false
  let generation = 0
  let current: AbortController | undefined
  let clearTimer: (() => void) | undefined
  let failures = 0
  let cooldown = 0
  let retryAt = 0
  let checkedExpiry = -Infinity

  function schedule(delay: number, expiry?: number) {
    clearTimer?.()
    if (!mounted || stopped || document.hidden) return
    const deadline = Math.max(cooldown, performance.now() + delay)
    clearTimer = afterDeadline(deadline, () => {
      if (expiry !== undefined) checkedExpiry = Math.max(expiry, Date.now())
      refresh()
    })
  }

  function refresh() {
    if (!read || !mounted || stopped || current || document.hidden) return
    if (performance.now() < cooldown) {
      schedule(0)
      return
    }
    clearTimer?.()
    const controller = new AbortController()
    const version = ++generation
    current = controller

    async function run(load: Read) {
      let delay: number | undefined
      let expiry: number | undefined
      try {
        const snapshot = await load(controller.signal)
        if (version !== generation) return
        failures = 0
        retryAt = 0
        if (snapshot.activeCount > 0) delay = INTERVAL

        // An overdue snapshot may survive a refresh when client and server
        // clocks disagree. Reconcile it once, then wait for new evidence.
        const next = Math.min(...snapshot.expirations.filter(time => time > checkedExpiry))
        if (Number.isFinite(next)) {
          const remaining = Math.max(1_000, next - Date.now())
          if (remaining <= (delay ?? Infinity)) {
            expiry = next
            delay = remaining
          }
        }
      } catch (error) {
        if (version !== generation) return
        const failure = jobError(error, 'POLL')
        if (failure.kind === 'auth') stopped = true
        if (failure.kind === 'rate') {
          cooldown = performance.now() + Math.max(1_000, failure.retryAfterMs ?? 60_000)
          delay = 0
        }
        if (failure.kind === 'transient') {
          if (failures < BACKOFF.length) {
            delay = Math.min(30_000, BACKOFF[failures++])
            retryAt = performance.now() + delay
          } else {
            retryAt = Infinity
          }
        }
      } finally {
        if (version === generation) {
          current = undefined
          if (delay !== undefined) schedule(delay, expiry)
        }
      }
    }
    void run(read)
  }

  function discard() {
    generation++
    clearTimer?.()
    current?.abort()
    current = undefined
  }

  function invalidate() {
    discard()
    refresh()
  }

  function visibilityChanged() {
    if (document.hidden) clearTimer?.()
    else if (!current && Number.isFinite(retryAt)) {
      schedule(Math.max(0, retryAt - performance.now()))
    }
  }

  function mount() {
    mounted = true
    const version = ++generation
    // StrictMode's first setup may be cleaned up before any I/O is needed.
    void Promise.resolve().then(() => {
      if (generation === version) refresh()
    })
    document.addEventListener('visibilitychange', visibilityChanged)
    return () => {
      mounted = false
      discard()
      document.removeEventListener('visibilitychange', visibilityChanged)
    }
  }

  return { mount, refresh, invalidate }
}

export function useJobPolling(read: Read | null) {
  const polling = useMemo(() => createPolling(read), [read])
  useLayoutEffect(() => polling.mount(), [polling])
  return polling
}
