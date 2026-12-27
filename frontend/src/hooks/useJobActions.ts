import { useLayoutEffect, useMemo, useSyncExternalStore } from 'react'
import { cancelQueuedJob, submitMatrixJob } from '../api/jobApi'
import { afterDeadline, jobError } from '../api/jobErrors'
import type { JobError } from '../api/jobErrors'
import type { CancelledJob, JobSubmissionResponse, MatrixJobRequest } from '../types/jobs'
import { useAuth } from './useAuth'

export type JobChange =
  | { kind: 'accepted'; response: JobSubmissionResponse }
  | { kind: 'cancelled'; response: CancelledJob }

interface ActionState {
  pending: 'submit' | 'cancel' | null
  coolingDown: boolean
  feedback: JobChange | { kind: 'error'; error: JobError; uncertain: boolean } | null
}

type Reconcile = (change?: JobChange) => void

function createActions(token: string | null, owner: number | undefined) {
  let state: ActionState = { pending: null, coolingDown: false, feedback: null }
  const listeners = new Set<() => void>()
  let mounted = false
  let current: AbortController | undefined
  let clearTimer: (() => void) | undefined

  function update(next: Partial<ActionState>) {
    state = { ...state, ...next }
    listeners.forEach(notify => notify())
  }

  async function run(action: { request: MatrixJobRequest } | { jobId: string }, reconcile: Reconcile) {
    // Set the guard synchronously, including for two clicks in the same render.
    if (!mounted || !token || owner === undefined || current || state.coolingDown) return
    const controller = new AbortController()
    current = controller
    const submitting = 'request' in action
    update({ pending: submitting ? 'submit' : 'cancel', feedback: null })
    try {
      const change: JobChange = submitting
        ? { kind: 'accepted', response: await submitMatrixJob(action.request, token, controller.signal) }
        : { kind: 'cancelled', response: await cancelQueuedJob(action.jobId, token, controller.signal) }
      if (controller.signal.aborted) return
      update({ feedback: change })
      reconcile(change)
      return change
    } catch (cause) {
      if (controller.signal.aborted) return
      const error = jobError(cause, 'SUBMIT')
      if (error.kind === 'rate') {
        update({ coolingDown: true })
        const deadline = performance.now() + Math.max(1_000, error.retryAfterMs ?? 60_000)
        clearTimer = afterDeadline(deadline, () => update({ coolingDown: false }))
      }

      const uncertain = error.kind === 'aborted' ||
        (error.kind === 'transient' && error.status === null)
      if (uncertain) {
        error.message = submitting
          ? 'The server may have accepted this job. Check the list before submitting again.'
          : 'Cancellation could not be confirmed. Check the job status before trying again.'
      }
      update({ feedback: { kind: 'error', error, uncertain } })
      if (uncertain || error.status === 409 || error.status === 404 || error.status === 500) {
        reconcile()
      }
    } finally {
      if (current === controller) {
        current = undefined
        update({ pending: null })
      }
    }
  }

  return {
    mount() {
      mounted = true
      return () => {
        mounted = false
        clearTimer?.()
        current?.abort()
        current = undefined
      }
    },
    subscribe(notify: () => void) {
      listeners.add(notify)
      return () => listeners.delete(notify)
    },
    snapshot: () => state,
    run,
  }
}

export function useJobActions(reconcile: Reconcile) {
  const { accessToken, user } = useAuth()
  const owner = user?.id
  // Callback identity must not reset an in-flight guard or a rate window.
  const actions = useMemo(() => createActions(accessToken, owner), [accessToken, owner])
  useLayoutEffect(() => actions.mount(), [actions])
  const state = useSyncExternalStore(actions.subscribe, actions.snapshot)
  return {
    ...state,
    submit: (request: MatrixJobRequest) => actions.run({ request }, reconcile),
    cancel: (jobId: string) => actions.run({ jobId }, reconcile),
  }
}
