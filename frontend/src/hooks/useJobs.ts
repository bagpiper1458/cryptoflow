import { useCallback, useMemo, useSyncExternalStore } from 'react'
import { getJob, getJobs, jobQuery } from '../api/jobApi'
import { jobError } from '../api/jobErrors'
import type { JobError } from '../api/jobErrors'
import type { JobListQuery, JobPageResponse, JobStatus, JobStatusResponse } from '../types/jobs'
import { useAuth } from './useAuth'
import { useJobActions, type JobChange } from './useJobActions'
import { useJobPolling } from './useJobPolling'

interface ReadState {
  query: ReturnType<typeof jobQuery>
  data: JobPageResponse | null
  selectedId: string | null
  selected: JobStatusResponse | null
  refreshing: boolean
  error: JobError | null
}

// Each authenticated session owns its snapshots and its in-flight reads.
// A token or owner change replaces the store during render, before effects run.
function createReader(token: string | null, owner: number | undefined) {
  const enabled = !!token && owner !== undefined
  const listeners = new Set<() => void>()
  let state: ReadState = {
    query: jobQuery({}), data: null, selectedId: null, selected: null,
    refreshing: enabled, error: null,
  }

  function update(next: Partial<ReadState>) {
    state = { ...state, ...next }
    listeners.forEach(notify => notify())
  }

  async function read(signal: AbortSignal) {
    if (!token) throw new Error('Missing session.')
    update({ refreshing: true })
    try {
      let query = state.query
      const list = async () => {
        const page = await getJobs(token, query, signal)
        signal.throwIfAborted()
        return page
      }
      const validPage = async () => {
        const page = await list()
        signal.throwIfAborted()
        // At most one correction per cycle, including reconciliation after a 404.
        if (query.page === 0 || query.page < page.totalPages) return page
        query = { ...query, page: 0 }
        update({ query, data: null })
        return list()
      }
      let data = await validPage()
      signal.throwIfAborted()
      const id = state.selectedId
      let selected = data.jobs.find(job => job.jobId === id) ?? null
      const previous = state.selected
      if (!selected && previous?.jobId === id && previous.expiresAt &&
          Date.parse(previous.expiresAt) > Date.now()) {
        // Terminal results cannot change. Check again at expiry, without a
        // separate detail request on every tick for other active jobs.
        selected = previous
      }
      if (id && !selected) {
        try {
          selected = await getJob(id, token, signal)
          signal.throwIfAborted()
        } catch (cause) {
          signal.throwIfAborted()
          if (jobError(cause, 'POLL').status !== 404) throw cause
          update({ selectedId: null, selected: null })
          data = await validPage()
          signal.throwIfAborted()
        }
      }
      update({ data, selected, refreshing: false, error: null })
      const visible = selected ? [...data.jobs, selected] : data.jobs
      return {
        activeCount: data.activeCount,
        expirations: visible.flatMap(job => job.expiresAt ? [Date.parse(job.expiresAt)] : []),
      }
    } catch (cause) {
      if (!signal.aborted) {
        const error = jobError(cause, 'POLL')
        update({ refreshing: false, error: error.kind === 'aborted' ? null : error })
      }
      throw cause
    }
  }

  return {
    read: enabled ? read : null,
    subscribe(notify: () => void) {
      listeners.add(notify)
      return () => listeners.delete(notify)
    },
    snapshot: () => state,
    changeQuery(patch: JobListQuery) {
      const query = jobQuery({ ...state.query, ...patch })
      update({ query, data: null, refreshing: enabled })
    },
    select(id: string | null) {
      const selected = state.data?.jobs.find(job => job.jobId === id) ?? null
      const reload = state.refreshing || (!!id && !selected)
      update({ selectedId: id, selected })
      return reload
    },
    reconcile(selectionAtStart: string | null, change?: JobChange) {
      if (change?.kind === 'accepted' && state.selectedId === selectionAtStart) {
        update({ selectedId: change.response.jobId, selected: null })
      }
      if (change?.kind === 'cancelled') {
        const confirmed = change.response
        const selected = state.selectedId === confirmed.jobId ? confirmed : state.selected
        // A filtered page can change membership and counts. Re-fetch it rather
        // than guessing the replacement row or deriving owner-wide counts.
        const affected = state.data?.jobs.some(job => job.jobId === confirmed.jobId)
        update({ selected, data: affected ? null : state.data })
      }
    },
  }
}

export function useJobs() {
  const { accessToken, user } = useAuth()
  const owner = user?.id
  const reader = useMemo(() => createReader(accessToken, owner), [accessToken, owner])
  const state = useSyncExternalStore(reader.subscribe, reader.snapshot)
  const polling = useJobPolling(reader.read)
  const reconcile = useCallback((change?: JobChange) => {
    reader.reconcile(state.selectedId, change)
    polling.invalidate()
  }, [reader, polling, state.selectedId])
  const actions = useJobActions(reconcile)

  function changeQuery(patch: JobListQuery) {
    reader.changeQuery(patch)
    polling.invalidate()
  }

  const status = !reader.read ? 'idle'
    : state.error ? (state.data ? 'stale' : 'error')
    : !state.data ? 'loading'
    : state.data.jobs.length ? 'success' : 'empty'

  return {
    ...state, status, actions,
    activeCount: state.data?.activeCount ?? null,
    refresh: polling.refresh,
    setPage: (page: number) => changeQuery({ page }),
    setSize: (size: number) => changeQuery({ size, page: 0 }),
    setStatus: (status?: JobStatus) => changeQuery({ status, page: 0 }),
    selectJob(id: string | null) {
      if (reader.select(id)) polling.invalidate()
    },
  }
}
