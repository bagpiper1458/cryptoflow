// @vitest-environment jsdom

import '../test/setup'

import {
  describe,
  expect,
  it,
  vi,
} from 'vitest'

import {
  render,
  screen,
} from '@testing-library/react'

import userEvent from '@testing-library/user-event'

import { http, HttpResponse } from 'msw/http'
import { delay } from 'msw/utils/delay'

import { server } from '../test/mocks/server'

import {
  STATUS_URL,
  ONLINE_STATUS,
} from '../test/mocks/handlers'

import BackendStatus from './BackendStatus'

describe('BackendStatus', () => {
  it('displays loading state and disables refresh', async () => {
    server.use(
      http.get(STATUS_URL, async () => {
        await delay(100)

        return HttpResponse.json(ONLINE_STATUS)
      }),
    )

    render(<BackendStatus />)

    const status = screen.getByRole('status')

    const refresh = screen.getByRole('button', {
      name: 'Refresh backend status',
    })

    expect(status).toHaveTextContent(
      'Connecting to backend...',
    )

    expect(refresh).toBeDisabled()

    expect(
      await screen.findByText('Backend connected'),
    ).toBeInTheDocument()

    expect(refresh).toBeEnabled()
  })

  it('requests the status endpoint and displays online state', async () => {
    const handleRequest = vi.fn()

    server.use(
      http.get(STATUS_URL, ({ request }) => {
        handleRequest(
          request.headers.get('Accept'),
        )

        return HttpResponse.json(ONLINE_STATUS)
      }),
    )

    render(<BackendStatus />)

    expect(
      await screen.findByText('Backend connected'),
    ).toBeInTheDocument()

    expect(handleRequest).toHaveBeenCalledTimes(1)

    expect(handleRequest).toHaveBeenCalledWith(
      'application/json',
    )

    expect(
      screen.getByRole('status'),
    ).toHaveAttribute('aria-live', 'polite')
  })

  it('displays offline state when backend status is DOWN', async () => {
    server.use(
      http.get(STATUS_URL, () => {
        return HttpResponse.json({
          application: 'CryptoFlow',
          status: 'DOWN',
        })
      }),
    )

    render(<BackendStatus />)

    expect(
      await screen.findByText(
        'Unexpected backend status',
      ),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('button', {
        name: 'Refresh backend status',
      }),
    ).toBeEnabled()
  })

  it('rejects an unexpected backend application', async () => {
    server.use(
      http.get(STATUS_URL, () => {
        return HttpResponse.json({
          application: 'OtherApplication',
          status: 'UP',
        })
      }),
    )

    render(<BackendStatus />)

    expect(
      await screen.findByText(
        'Unexpected backend status',
      ),
    ).toBeInTheDocument()
  })

  it('displays a structured backend error', async () => {
    server.use(
      http.get(STATUS_URL, () => {
        return HttpResponse.json(
          {
            code: 'SERVICE_UNAVAILABLE',
            message: 'Backend is temporarily unavailable.',
          },
          {
            status: 503,
          },
        )
      }),
    )

    render(<BackendStatus />)

    expect(
      await screen.findByText(
        'Backend is temporarily unavailable.',
      ),
    ).toBeInTheDocument()
  })

  it('displays a generic HTTP gateway error', async () => {
    server.use(
      http.get(STATUS_URL, () => {
        return new HttpResponse('Bad Gateway', {
          status: 502,
        })
      }),
    )

    render(<BackendStatus />)

    expect(
      await screen.findByText(
        'The request failed with HTTP status 502.',
      ),
    ).toBeInTheDocument()
  })

  it('handles a network connection failure', async () => {
    const handleRequest = vi.fn()

    server.use(
      http.get(STATUS_URL, () => {
        handleRequest()

        return HttpResponse.error()
      }),
    )

    render(<BackendStatus />)

    expect(
      await screen.findByText(
        'Unable to connect to the backend.',
      ),
    ).toBeInTheDocument()

    expect(handleRequest).toHaveBeenCalledTimes(1)

    expect(
      screen.getByRole('button', {
        name: 'Refresh backend status',
      }),
    ).toBeEnabled()
  })

  it('recovers successfully after retrying a failed request', async () => {
    const user = userEvent.setup()

    let requestCount = 0

    server.use(
      http.get(STATUS_URL, () => {
        requestCount += 1

        if (requestCount === 1) {
          return new HttpResponse('Bad Gateway', {
            status: 502,
          })
        }

        return HttpResponse.json(ONLINE_STATUS)
      }),
    )

    render(<BackendStatus />)

    expect(
      await screen.findByText(
        'The request failed with HTTP status 502.',
      ),
    ).toBeInTheDocument()

    await user.click(
      screen.getByRole('button', {
        name: 'Refresh backend status',
      }),
    )

    expect(
      await screen.findByText('Backend connected'),
    ).toBeInTheDocument()

    expect(requestCount).toBe(2)

    expect(
      screen.queryByText(
        'The request failed with HTTP status 502.',
      ),
    ).not.toBeInTheDocument()
  })
})