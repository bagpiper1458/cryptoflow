// @vitest-environment jsdom

import '../test/setup'
import { StrictMode } from 'react'
import { MemoryRouter } from 'react-router'
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { http, HttpResponse } from 'msw/http'

import { AuthContext, type AuthContextValue } from '../contexts/AuthContext'
import AppRoutes from '../routes/AppRoutes'
import * as api from '../api/jobApi'
import { server } from '../test/mocks/server'
import {
  accepted, cancelled, deferred, jobHandlers, jobsUrl, page, queued, running, session,
} from '../test/mocks/jobHandlers'
import JobsPage from './JobsPage'

const signedOut = { ...session, accessToken: null, user: null, isAuthenticated: false }
const details = () => within(screen.getByRole('region', { name: 'Job details' }))
const row = (id: string) => screen.findByRole('button', { name: 'View details for ' + id })
const submit = () => screen.getByRole<HTMLButtonElement>('button', { name: 'Submit job' })
const refresh = () => screen.getByRole('button', { name: 'Refresh' })

function workspace(value: AuthContextValue = session) {
  return render(
    <MemoryRouter initialEntries={['/jobs']}>
      <AuthContext.Provider value={value}><AppRoutes /></AuthContext.Provider>
    </MemoryRouter>,
  )
}

function content(value: AuthContextValue = session) {
  return (
    <StrictMode>
      <AuthContext.Provider value={value}><JobsPage /></AuthContext.Provider>
    </StrictMode>
  )
}

beforeEach(() => server.use(...jobHandlers))
afterEach(() => {
  cleanup()
  vi.useRealTimers()
  vi.restoreAllMocks()
})

describe('Jobs workspace', () => {
  it('loads the protected page in the existing workspace with research navigation and breadcrumb', async () => {
    workspace()
    expect(await screen.findByRole('heading', { level: 1, name: 'Matrix Jobs' })).toBeVisible()
    const navigation = within(screen.getByRole('navigation', { name: 'Workspace navigation' }))
    const links = navigation.getAllByRole('link')
    expect(links.map(link => link.textContent))
      .toEqual(['Dashboard', 'Encrypt', 'Decrypt', 'History', 'Jobs', 'Benchmarks'])
    expect(navigation.getByRole('link', { name: 'Jobs' })).toHaveAttribute('aria-current', 'page')
    const breadcrumb = within(screen.getByRole('navigation', { name: 'Breadcrumb' }))
    expect(breadcrumb.getByRole('link', { name: 'Dashboard' })).toHaveAttribute('href', '/dashboard')
    expect(breadcrumb.getByText('Matrix Jobs')).toHaveAttribute('aria-current', 'page')
    expect(await row(queued.jobId)).toBeVisible()
  })

  it('redirects anonymous requests to login without loading jobs', async () => {
    const list = vi.spyOn(api, 'getJobs')
    workspace(signedOut)
    expect(await screen.findByRole('heading', { name: 'Welcome back' })).toBeVisible()
    expect(list).not.toHaveBeenCalled()
    expect(screen.queryByRole('navigation', { name: 'Workspace navigation' })).not.toBeInTheDocument()
  })

  it('keeps the original workspace breadcrumb when navigating away', async () => {
    const user = userEvent.setup()
    workspace()
    await row(queued.jobId)
    await user.click(screen.getByRole('link', { name: 'Encrypt' }))
    const breadcrumb = within(screen.getByRole('navigation', { name: 'Breadcrumb' }))
    expect(await breadcrumb.findByText('Encryption')).toBeVisible()
    expect(breadcrumb.getByRole('link', { name: 'Workspace' })).toHaveAttribute('href', '/dashboard')
    await waitFor(() => expect(screen.queryByText('New verification')).not.toBeInTheDocument())
  })

  it('accepts one submission, waits for a real snapshot and fetches an off-page job', async () => {
    const user = userEvent.setup()
    const post = vi.fn()
    const detail = vi.fn()
    const list = vi.fn()
    const submitted = deferred<void>()
    const reconcile = deferred<void>()
    const snapshot = { ...running, jobId: accepted.jobId }
    server.use(
      http.get(jobsUrl, async () => {
        list()
        if (list.mock.calls.length > 1) await reconcile.promise
        return HttpResponse.json(page())
      }),
      http.post(jobsUrl + '/matrix', async ({ request }) => {
        post(await request.json())
        await submitted.promise
        return HttpResponse.json(accepted, { status: 202 })
      }),
      http.get(jobsUrl + '/:id', ({ params }) => {
        detail(params.id)
        return HttpResponse.json(snapshot)
      }),
    )
    render(content())
    expect(await screen.findByText('No jobs yet')).toBeVisible()
    try {
      await user.dblClick(submit())
      expect(screen.getByRole('button', { name: /Submitting/ })).toBeDisabled()
      await waitFor(() => expect(post).toHaveBeenCalledExactlyOnceWith({
        matrixType: 'TOEPLITZ', dimension: 128, vectorCount: 16, fixtureId: 'STANDARD_1',
      }))
      submitted.resolve()
      expect(await screen.findByText(/Submission accepted/)).toBeVisible()
      expect(details().getByText(accepted.jobId)).toBeVisible()
      expect(details().queryByText('Queued')).not.toBeInTheDocument()
      reconcile.resolve()
      expect(await details().findByText('Running')).toBeVisible()
      expect(detail).toHaveBeenCalledExactlyOnceWith(accepted.jobId)
      expect(list).toHaveBeenCalledTimes(2)
    } finally {
      submitted.resolve()
      reconcile.resolve()
    }
  })

  it('uses server pages, keeps off-page selection, resets filters and coalesces detail reads', async () => {
    const user = userEvent.setup()
    const queries: string[] = []
    const detail = vi.fn()
    server.use(
      http.get(jobsUrl, ({ request }) => {
        const url = new URL(request.url)
        queries.push(url.search)
        const index = Number(url.searchParams.get('page'))
        const size = Number(url.searchParams.get('size'))
        const filtered = url.searchParams.has('status')
        return HttpResponse.json(page([index || filtered ? running : queued], {
          size, page: index, totalElements: 11, totalPages: Math.ceil(11 / size), hasNext: !index && size === 10,
        }))
      }),
      http.get(jobsUrl + '/:id', ({ params }) => {
        detail(params.id)
        return HttpResponse.json(queued)
      }),
    )
    render(content())
    await user.click(await row(queued.jobId))
    expect(screen.getByRole('region', { name: 'Job details' })).toHaveFocus()
    expect(detail).not.toHaveBeenCalled()
    await user.click(screen.getByRole('button', { name: 'Next page' }))
    expect(await screen.findByText('Page 2 of 2')).toBeVisible()
    expect(details().getByText(queued.jobId)).toBeVisible()
    expect(detail).toHaveBeenCalledExactlyOnceWith(queued.jobId)
    const status = screen.getByRole('combobox', { name: 'Status' })
    await user.selectOptions(status, 'RUNNING')
    expect(await screen.findByText('Page 1 of 2')).toBeVisible()
    await user.selectOptions(screen.getByRole('combobox', { name: 'Rows per page' }), '32')
    expect(await screen.findByText('Page 1 of 1')).toBeVisible()
    await user.selectOptions(status, '')
    await row(queued.jobId)
    expect(queries).toEqual([
      '?page=0&size=10', '?page=1&size=10', '?page=0&size=10&status=RUNNING',
      '?page=0&size=32&status=RUNNING', '?page=0&size=32',
    ])
    expect(detail).toHaveBeenCalledTimes(3)
    await user.click(details().getByRole('button', { name: 'Close job details' }))
    expect(screen.getByRole('region', { name: 'Your jobs' })).toHaveFocus()
  })

  it('clears unavailable selection only after an actual detail 404 and refreshes the list', async () => {
    const user = userEvent.setup()
    const list = vi.fn()
    const detail = vi.fn()
    server.use(
      http.get(jobsUrl, () => {
        list()
        return HttpResponse.json(page(list.mock.calls.length === 1 ? [queued] : []))
      }),
      http.get(jobsUrl + '/:id', () => {
        detail()
        return HttpResponse.json({ code: 'JOB_NOT_FOUND', message: 'Unavailable' }, { status: 404 })
      }),
    )
    render(content())
    await user.click(await row(queued.jobId))
    await user.click(refresh())
    expect(await screen.findByText('No jobs yet')).toBeVisible()
    expect(details().getByText(/Select a job/)).toBeVisible()
    expect(detail).toHaveBeenCalledOnce()
    expect(list).toHaveBeenCalledTimes(3)
  })

  it('waits for server cancellation and displays the original timestamps', async () => {
    const user = userEvent.setup()
    const response = deferred<void>()
    const cancel = vi.fn()
    let completed = false
    server.use(
      http.get(jobsUrl, () => HttpResponse.json(page([completed ? cancelled : queued]))),
      http.post(jobsUrl + '/:id/cancel', async ({ request }) => {
        cancel(request.url, await request.text())
        await response.promise
        completed = true
        return HttpResponse.json(cancelled)
      }),
    )
    render(content())
    await user.click(await row(queued.jobId))
    try {
      await user.click(details().getByRole('button', { name: 'Cancel job' }))
      expect(details().getByText('Queued')).toBeVisible()
      expect(submit()).toBeDisabled()
      expect(details().queryByText('Cancelled')).not.toBeInTheDocument()
      response.resolve()
      expect(await screen.findByText(/Cancellation confirmed/)).toBeVisible()
      expect(cancel).toHaveBeenCalledExactlyOnceWith(jobsUrl + '/' + queued.jobId + '/cancel', '')
      expect(details().getByText('Cancelled')).toBeVisible()
      expect(details().queryByRole('button', { name: 'Cancel job' })).not.toBeInTheDocument()
      expect(details().getByText('Completed').nextElementSibling?.firstElementChild)
        .toHaveAttribute('datetime', cancelled.completedAt)
      expect(await row(queued.jobId)).toHaveTextContent('Cancelled')
    } finally {
      response.resolve()
    }
  })

  it('reconciles a 409 to running and never optimistically cancels', async () => {
    const user = userEvent.setup()
    const cancel = vi.fn()
    server.use(
      http.get(jobsUrl, () => HttpResponse.json(page([cancel.mock.calls.length
        ? { ...running, jobId: queued.jobId } : queued]))),
      http.post(jobsUrl + '/:id/cancel', () => {
        cancel()
        return HttpResponse.json({ code: 'JOB_NOT_CANCELLABLE', message: 'Internal text' }, { status: 409 })
      }),
    )
    render(content())
    await user.click(await row(queued.jobId))
    await user.click(details().getByRole('button', { name: 'Cancel job' }))
    expect(await screen.findByText(/can no longer be cancelled/)).toBeVisible()
    expect(await details().findByText('Running')).toBeVisible()
    expect(screen.queryByText('Internal text')).not.toBeInTheDocument()
    expect(cancel).toHaveBeenCalledOnce()
  })

  it.each([
    ['JOB_ACTIVE_LIMIT_EXCEEDED', /active job to finish/],
    ['JOB_RETAINED_LIMIT_EXCEEDED', /retained jobs to expire/],
    ['JOB_RATE_LIMIT_EXCEEDED', /Submissions and cancellations are paused/],
  ] as const)('preserves input and distinguishes %s from other restrictions', async (code, message) => {
    const user = userEvent.setup()
    server.use(http.post(jobsUrl + '/matrix', () => HttpResponse.json({ code, message: 'Denied' },
      { status: 429, headers: { 'Retry-After': '60' } })))
    render(content())
    await user.click(await row(queued.jobId))
    const count = screen.getByRole('spinbutton')
    await user.clear(count)
    await user.type(count, '123')
    await user.click(submit())
    expect(await screen.findByText(message)).toBeVisible()
    expect(count).toHaveValue(123)
    const blocked = code === 'JOB_RATE_LIMIT_EXCEEDED'
    expect(submit().disabled).toBe(blocked)
    expect(details().getByRole<HTMLButtonElement>('button', { name: 'Cancel job' }).disabled).toBe(blocked)
    expect(refresh()).toBeEnabled()
  })

  it('keeps usable stale data and recovers on manual refresh', async () => {
    const user = userEvent.setup()
    render(content())
    await row(queued.jobId)
    server.use(http.get(jobsUrl, () => HttpResponse.json({
      code: 'JOB_SERVICE_UNAVAILABLE', message: 'Ignored',
    }, { status: 503 }), { once: true }))
    await user.click(refresh())
    expect(await screen.findByRole('alert')).toHaveTextContent('Showing the last available data.')
    await user.click(await row(queued.jobId))
    expect(details().getByText('Queued')).toBeVisible()
    await user.click(refresh())
    await waitFor(() => expect(screen.queryByRole('alert')).not.toBeInTheDocument())
    expect(await row(queued.jobId)).toBeEnabled()
  })

  it('does not claim an empty page when POLL is limited or allow manual bypass', async () => {
    const get = vi.fn()
    server.use(http.get(jobsUrl, () => {
      get()
      return HttpResponse.json({ code: 'JOB_RATE_LIMIT_EXCEEDED', message: 'Denied' },
        { status: 429, headers: { 'Retry-After': '60' } })
    }))
    render(content())
    expect(await screen.findByRole('alert')).toHaveTextContent(/Updates paused/)
    expect(screen.queryByText('No jobs yet')).not.toBeInTheDocument()
    expect(refresh()).toBeDisabled()
    expect(submit()).toBeEnabled()
    fireEvent.change(screen.getByRole('combobox', { name: 'Status' }), { target: { value: 'FAILED' } })
    expect(get).toHaveBeenCalledOnce()
  })

  it.each(['submit', 'cancel'])('explains uncertain %s outcomes without replay', async operation => {
    const user = userEvent.setup()
    const post = vi.fn()
    const url = operation === 'submit' ? '/matrix' : '/:id/cancel'
    server.use(http.post(jobsUrl + url, () => {
      post()
      return HttpResponse.error()
    }))
    render(content())
    await user.click(await row(queued.jobId))
    await user.click(operation === 'submit' ? submit() : details().getByRole('button', { name: 'Cancel job' }))
    expect(await screen.findByText(operation === 'submit'
      ? /may have accepted this job/ : /Cancellation could not be confirmed/)).toBeVisible()
    await waitFor(() => expect(refresh()).toBeEnabled())
    expect(details().getByText('Queued')).toBeVisible()
    expect(post).toHaveBeenCalledOnce()
  })

  it('drops old user data synchronously and aborts outstanding requests on logout and unmount', async () => {
    const request = deferred<ReturnType<typeof page>>()
    const get = vi.spyOn(api, 'getJobs').mockResolvedValueOnce(page([queued])).mockReturnValue(request.promise)
    const { rerender, unmount } = render(content())
    await userEvent.click(await row(queued.jobId))
    const another = { ...session, user: { ...session.user!, id: session.user!.id + 1 } }
    rerender(content(another))
    expect(screen.queryByText(queued.jobId)).not.toBeInTheDocument()
    await waitFor(() => expect(get).toHaveBeenCalledTimes(2))
    rerender(content(signedOut))
    expect(get.mock.calls[1][2]?.aborted).toBe(true)
    expect(screen.queryByRole('form')).not.toBeInTheDocument()
    rerender(content())
    await waitFor(() => expect(get).toHaveBeenCalledTimes(3))
    unmount()
    expect(get.mock.calls[2][2]?.aborted).toBe(true)
    await act(async () => request.resolve(page([running])))
    expect(get).toHaveBeenCalledTimes(3)
  })

  it('uses one StrictMode polling stream driven by owner activity and stops after completion', async () => {
    vi.useFakeTimers()
    const scheduled = vi.spyOn(window, 'setTimeout')
    const cleared = vi.spyOn(window, 'clearTimeout')
    const completed = { ...cancelled, expiresAt: new Date(Date.now() + 300_000).toISOString() }
    const get = vi.spyOn(api, 'getJobs').mockResolvedValueOnce(page([], { activeCount: 1 }))
      .mockResolvedValueOnce(page([queued])).mockResolvedValue(page([completed]))
    const detail = vi.spyOn(api, 'getJob')
    const { unmount } = render(content())
    async function advance(ms: number) {
      await act(async () => { await vi.advanceTimersByTimeAsync(ms) })
    }
    await advance(0)
    expect(get).toHaveBeenCalledOnce()
    expect(screen.getByText(/Active across all pages/)).toHaveTextContent('1')
    await advance(4999)
    expect(get).toHaveBeenCalledOnce()
    await advance(1)
    expect(get).toHaveBeenCalledTimes(2)
    fireEvent.click(screen.getByRole('button', { name: /View details for/ }))
    await advance(5000)
    expect(details().getByText('Cancelled')).toBeVisible()
    await advance(60000)
    expect(get).toHaveBeenCalledTimes(3)
    expect(detail).not.toHaveBeenCalled()
    const expiry = scheduled.mock.calls.findIndex(([, delay]) => delay === 290_000)
    expect(expiry).toBeGreaterThanOrEqual(0)
    unmount()
    expect(cleared).toHaveBeenCalledWith(scheduled.mock.results[expiry].value)
    // jsdom schedules focus repair on the next rendering frame after DOM removal.
    await advance(Math.ceil(1000 / 60))
    expect(vi.getTimerCount()).toBe(0)
    expect(get).toHaveBeenCalledTimes(3)
  })
})
