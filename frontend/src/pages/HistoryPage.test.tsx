// @vitest-environment jsdom

import '../test/setup'

import {
  beforeEach,
  afterEach,
  describe,
  expect,
  it,
  vi,
} from 'vitest'

import {
  render,
  screen,
  waitFor,
  within,
} from '@testing-library/react'

import userEvent from '@testing-library/user-event'

import { MemoryRouter } from 'react-router'

import { http, HttpResponse } from 'msw/http'

import HistoryPage from './HistoryPage'

import apiClient from '../api/client'

import { AuthContext } from '../contexts/AuthContext'
import type { AuthContextValue } from '../contexts/AuthContext'

import { server } from '../test/mocks/server'

import {
  API_BASE_URL,
  TEST_ACCESS_TOKEN,
  TEST_USER,
} from '../test/mocks/handlers'

import type {
  OperationResponse,
  OperationHistoryResponse,
  OperationStatisticsResponse,
} from '../types/crypto'

const STATISTICS_URL =
  `${API_BASE_URL}/crypto/statistics`

const HISTORY_URL =
  `${API_BASE_URL}/crypto/operations`

const STATISTICS: OperationStatisticsResponse = {
  totalOperations: 12,
  encryptionCount: 8,
  decryptionCount: 4,
}

const EMPTY_STATISTICS: OperationStatisticsResponse = {
  totalOperations: 0,
  encryptionCount: 0,
  decryptionCount: 0,
}

const statisticsRequests = vi.fn()
const historyRequests = vi.fn()

// Deterministic server-side pagination fixtures.
function createHistory(
  page: number,
  size: number,
  totalElements = 12,
): OperationHistoryResponse {
  const offset = page * size

  const count = Math.max(
    0,
    Math.min(size, totalElements - offset),
  )

  const operations: OperationResponse[] =
    Array.from({ length: count }, (_, index) => {
      const id = totalElements - offset - index

      return {
        id,

        operationType:
          id % 3 === 0 ? 'DECRYPT' : 'ENCRYPT',

        createdAt: new Date(
          Date.UTC(2026, 11, 18) + id * 1000,
        ).toISOString(),
      }
    })

  const totalPages = Math.ceil(
    totalElements / size,
  )

  return {
    operations,
    page,
    size,
    totalElements,
    totalPages,
    hasNext: page + 1 < totalPages,
  }
}

function statisticsHandler(
  data = STATISTICS,
) {
  return http.get(
    STATISTICS_URL,
    ({ request }) => {
      statisticsRequests(
        request.headers.get('Authorization'),
      )

      return HttpResponse.json(data)
    },
  )
}

function recordHistoryRequest(request: Request) {
  const url = new URL(request.url)

  const page = url.searchParams.get('page')
  const size = url.searchParams.get('size')

  historyRequests(
    request.headers.get('Authorization'),
    page,
    size,
  )

  return {
    page: Number(page ?? '0'),
    size: Number(size ?? '5'),
  }
}

function historyHandler(totalElements = 12) {
  return http.get(
    HISTORY_URL,
    ({ request }) => {
      const { page, size } =
        recordHistoryRequest(request)

      return HttpResponse.json(
        createHistory(page, size, totalElements),
      )
    },
  )
}

beforeEach(() => {
  statisticsRequests.mockClear()
  historyRequests.mockClear()

  server.use(
    statisticsHandler(),
    historyHandler(),
  )
})

afterEach(() => {
  vi.restoreAllMocks()
})

function createAuth(
  overrides: Partial<AuthContextValue> = {},
): AuthContextValue {
  return {
    accessToken: TEST_ACCESS_TOKEN,
    user: TEST_USER,
    isAuthenticated: true,
    expiresAt: Date.now() + 900_000,
    signIn: vi.fn(async () => undefined),
    signOut: vi.fn(),
    ...overrides,
  }
}

function historyTree(auth: AuthContextValue) {
  return (
    <MemoryRouter initialEntries={['/history']}>
      <AuthContext.Provider value={auth}>
        <HistoryPage />
      </AuthContext.Provider>
    </MemoryRouter>
  )
}

function renderHistory(
  overrides: Partial<AuthContextValue> = {},
) {
  const user = userEvent.setup()
  const auth = createAuth(overrides)

  const result = render(historyTree(auth))

  return {
    user,
    auth,
    ...result,
  }
}

function getTable() {
  return screen.getByRole('table', {
    hidden: true,
  })
}

function getTableRows() {
  return within(getTable())
    .getAllByRole('row', { hidden: true })
    .slice(1)
}

function pagination() {
  return within(
    screen.getByRole('navigation', {
      name: 'Operation history pagination',
    }),
  )
}

function paginationButton(name: string) {
  return pagination().getByRole('button', {
    name,
  })
}

function pageSizeSelect() {
  return screen.getByRole('combobox', {
    name: 'Rows per page',
  })
}

function refreshButton() {
  return screen.getByRole('button', {
    name: 'Refresh',
  })
}

function expectStatistic(
  title: string,
  value: string,
) {
  const card = screen.getByRole('heading', {
    name: title,
  }).closest('article')

  if (!card) {
    throw new Error(`Missing statistic card: ${title}`)
  }

  expect(
    within(card).getByText(value, {
      exact: true,
    }),
  ).toBeInTheDocument()
}

async function waitForHistory() {
  await screen.findByRole('table', {
    hidden: true,
  })
}

async function waitForReady() {
  await screen.findByRole('heading', {
    name: 'Total Operations',
  })

  await waitForHistory()
}

async function waitForPage(
  page: number,
  totalPages: number,
) {
  await screen.findByText(
    `Page ${page} of ${totalPages}`,
    { exact: true },
  )
}

function deferred() {
  let release = () => {}

  const promise = new Promise<void>(
    (resolve) => {
      release = resolve
    },
  )

  return {
    promise,
    release,
  }
}

describe('Operation history rendering and API integration', () => {
  it('renders the history page and privacy information', async () => {
    renderHistory()

    expect(
      screen.getByRole('heading', {
        name: 'Operation History',
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('heading', {
        name: 'Operations',
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByText(
        'Privacy-conscious operation history',
      ),
    ).toBeInTheDocument()

    expect(
      screen.getByText(
        /Encryption keys, plaintext, ciphertext/,
      ),
    ).toBeInTheDocument()

    await waitForReady()

    expect(refreshButton()).toBeEnabled()
    expect(pageSizeSelect()).toBeEnabled()
  })

  it('requests statistics and the first history page with authentication', async () => {
    renderHistory()

    await waitForReady()

    expect(
      statisticsRequests,
    ).toHaveBeenCalledTimes(1)

    expect(
      statisticsRequests,
    ).toHaveBeenCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
    )

    expect(
      historyRequests,
    ).toHaveBeenCalledTimes(1)

    expect(
      historyRequests,
    ).toHaveBeenCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '0',
      '5',
    )
  })

  it('displays the correct statistics', async () => {
    renderHistory()

    await waitForReady()

    expectStatistic('Total Operations', '12')
    expectStatistic('Encryptions', '8')
    expectStatistic('Decryptions', '4')
  })

  it('renders desktop operation rows in server response order', async () => {
    renderHistory()

    await waitForReady()

    const table = getTable()
    const rows = getTableRows()

    expect(
      within(table).getByText('Operation ID'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('Operation Type'),
    ).toBeInTheDocument()

    expect(
      within(table).getByText('Created At'),
    ).toBeInTheDocument()

    expect(rows).toHaveLength(5)

    const expected =
      createHistory(0, 5).operations

    expected.forEach((operation, index) => {
      expect(
        within(rows[index]).getByText(
          `#${operation.id}`,
        ),
      ).toBeInTheDocument()

      expect(
        within(rows[index]).getByText(
          operation.operationType === 'ENCRYPT'
            ? 'Encryption'
            : 'Decryption',
        ),
      ).toBeInTheDocument()

      expect(
        rows[index].querySelector('time'),
      ).toHaveAttribute(
        'datetime',
        operation.createdAt,
      )
    })
  })

  it('renders equivalent operation data in the mobile cards', async () => {
    renderHistory()

    await waitForReady()

    const list = screen.getByRole('list', {
      hidden: true,
    })

    const items = within(list).getAllByRole(
      'listitem',
      { hidden: true },
    )

    expect(items).toHaveLength(5)

    const expected =
      createHistory(0, 5).operations

    expected.forEach((operation, index) => {
      expect(
        within(items[index]).getByText(
          `#${operation.id}`,
        ),
      ).toBeInTheDocument()

      expect(
        within(items[index]).getByText(
          operation.operationType === 'ENCRYPT'
            ? 'Encryption'
            : 'Decryption',
        ),
      ).toBeInTheDocument()

      expect(
        items[index].querySelector('time'),
      ).toHaveAttribute(
        'datetime',
        operation.createdAt,
      )
    })
  })
})

describe('Server-side pagination', () => {
  it('disables backward navigation on the first page', async () => {
    renderHistory()

    await waitForReady()

    expect(
      screen.getByText('Page 1 of 3'),
    ).toBeInTheDocument()

    expect(
      screen.getByText(
        /Showing 1.*5 of 12 operations/,
      ),
    ).toBeInTheDocument()

    expect(
      paginationButton('Page 1'),
    ).toHaveAttribute('aria-current', 'page')

    expect(
      paginationButton('First page'),
    ).toBeDisabled()

    expect(
      paginationButton('Previous page'),
    ).toBeDisabled()

    expect(
      paginationButton('Next page'),
    ).toBeEnabled()
  })

  it('navigates next and previous without refetching statistics', async () => {
    const { user } = renderHistory()

    await waitForReady()

    await user.click(
      paginationButton('Next page'),
    )

    await waitForPage(2, 3)

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '1',
      '5',
    )

    expect(
      within(getTableRows()[0]).getByText('#7'),
    ).toBeInTheDocument()

    expect(
      paginationButton('Page 2'),
    ).toHaveAttribute('aria-current', 'page')

    await user.click(
      paginationButton('Previous page'),
    )

    await waitForPage(1, 3)

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '0',
      '5',
    )

    expect(
      within(getTableRows()[0]).getByText('#12'),
    ).toBeInTheDocument()

    expect(
      historyRequests,
    ).toHaveBeenCalledTimes(3)

    expect(
      statisticsRequests,
    ).toHaveBeenCalledTimes(1)
  })

  it('supports direct numbered-page navigation', async () => {
    const { user } = renderHistory()

    await waitForReady()

    await user.click(
      paginationButton('Page 3'),
    )

    await waitForPage(3, 3)

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '2',
      '5',
    )

    expect(getTableRows()).toHaveLength(2)

    expect(
      within(getTableRows()[0]).getByText('#2'),
    ).toBeInTheDocument()

    expect(
      within(getTableRows()[1]).getByText('#1'),
    ).toBeInTheDocument()
  })

  it('supports first and last page navigation with correct boundaries', async () => {
    const { user } = renderHistory()

    await waitForReady()

    await user.click(
      paginationButton('Last accessible page'),
    )

    await waitForPage(3, 3)

    expect(
      paginationButton('Next page'),
    ).toBeDisabled()

    expect(
      paginationButton('Last accessible page'),
    ).toBeDisabled()

    expect(
      paginationButton('Previous page'),
    ).toBeEnabled()

    await user.click(
      paginationButton('First page'),
    )

    await waitForPage(1, 3)

    expect(
      paginationButton('First page'),
    ).toBeDisabled()

    expect(
      paginationButton('Next page'),
    ).toBeEnabled()

    expect(
      statisticsRequests,
    ).toHaveBeenCalledTimes(1)
  })

  it('resets to the first page when page size changes', async () => {
    const { user } = renderHistory()

    await waitForReady()

    await user.click(
      paginationButton('Next page'),
    )

    await waitForPage(2, 3)

    await user.selectOptions(
      pageSizeSelect(),
      '10',
    )

    await waitForPage(1, 2)

    expect(pageSizeSelect()).toHaveValue('10')

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '0',
      '10',
    )

    expect(getTableRows()).toHaveLength(10)

    expect(
      within(getTableRows()[0]).getByText('#12'),
    ).toBeInTheDocument()

    expect(
      statisticsRequests,
    ).toHaveBeenCalledTimes(1)
  })

  it('offers only supported page sizes', async () => {
    renderHistory()

    await waitForReady()

    const options = within(
      pageSizeSelect(),
    ).getAllByRole('option')

    expect(
      options.map(
        (option) =>
          (option as HTMLOptionElement).value,
      ),
    ).toEqual([
      '5',
      '10',
      '20',
      '50',
      '100',
    ])

    expect(pageSizeSelect()).toHaveValue('5')
  })

  it('limits navigation to the maximum accessible page', async () => {
    server.use(
      statisticsHandler({
        totalOperations: 50_010,
        encryptionCount: 33_340,
        decryptionCount: 16_670,
      }),

      historyHandler(50_010),
    )

    const { user } = renderHistory()

    await waitForReady()

    expect(
      screen.getByText(
        /first 10,001 pages/,
      ),
    ).toBeInTheDocument()

    await user.click(
      paginationButton('Last accessible page'),
    )

    expect(
      await screen.findByText(
        'Page 10,001 of 10,002',
      ),
    ).toBeInTheDocument()

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '10000',
      '5',
    )

    expect(
      paginationButton('Page 10001'),
    ).toHaveAttribute('aria-current', 'page')

    expect(
      paginationButton('Next page'),
    ).toBeDisabled()

    expect(
      paginationButton('Last accessible page'),
    ).toBeDisabled()

    expect(
      pagination().queryByRole('button', {
        name: 'Page 10002',
      }),
    ).not.toBeInTheDocument()
  })
})

describe('Empty and out-of-range history states', () => {
  it('displays the empty history state when no operations exist', async () => {
    server.use(
      statisticsHandler(EMPTY_STATISTICS),
      historyHandler(0),
    )

    renderHistory()

    expect(
      await screen.findByRole('heading', {
        name: 'No operations yet',
      }),
    ).toBeInTheDocument()

    await screen.findByRole('heading', {
      name: 'Total Operations',
    })

    expectStatistic('Total Operations', '0')
    expectStatistic('Encryptions', '0')
    expectStatistic('Decryptions', '0')

    expect(
      screen.getByRole('link', {
        name: 'Start encrypting',
      }),
    ).toHaveAttribute('href', '/encrypt')

    expect(
      screen.queryByRole('table', {
        hidden: true,
      }),
    ).not.toBeInTheDocument()

    expect(
      screen.queryByRole('navigation', {
        name: 'Operation history pagination',
      }),
    ).not.toBeInTheDocument()
  })

  it('recovers from an out-of-range page after the data shrinks', async () => {
    const { user } = renderHistory()

    await waitForReady()

    await user.click(
      paginationButton('Page 3'),
    )

    await waitForPage(3, 3)

    server.use(
      statisticsHandler({
        totalOperations: 3,
        encryptionCount: 2,
        decryptionCount: 1,
      }),

      historyHandler(3),
    )

    await user.click(refreshButton())

    expect(
      await screen.findByRole('heading', {
        name: 'No operations on this page',
      }),
    ).toBeInTheDocument()

    await user.click(
      screen.getByRole('button', {
        name: 'Return to first page',
      }),
    )

    await waitForPage(1, 1)

    expect(getTableRows()).toHaveLength(3)

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '0',
      '5',
    )
  })

  it('allows returning to the first page when all operations disappear', async () => {
    const { user } = renderHistory()

    await waitForReady()

    await user.click(
      paginationButton('Next page'),
    )

    await waitForPage(2, 3)

    server.use(
      statisticsHandler(EMPTY_STATISTICS),
      historyHandler(0),
    )

    await user.click(refreshButton())

    await screen.findByRole('heading', {
      name: 'No operations yet',
    })

    await user.click(
      screen.getByRole('button', {
        name: 'Return to first page',
      }),
    )

    await screen.findByRole('heading', {
      name: 'No operations yet',
    })

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '0',
      '5',
    )

    expect(
      screen.queryByRole('button', {
        name: 'Return to first page',
      }),
    ).not.toBeInTheDocument()
  })
})

describe('Independent loading states', () => {
  it('keeps statistics visible while history is loading', async () => {
    const pending = deferred()

    server.use(
      http.get(
        HISTORY_URL,
        async ({ request }) => {
          const { page, size } =
            recordHistoryRequest(request)

          await pending.promise

          return HttpResponse.json(
            createHistory(page, size),
          )
        },
      ),
    )

    renderHistory()

    try {
      await screen.findByRole('heading', {
        name: 'Total Operations',
      })

      expectStatistic('Total Operations', '12')

      expect(
        screen.getByText(
          'Loading operation history...',
        ),
      ).toBeInTheDocument()

      expect(pageSizeSelect()).toBeDisabled()
      expect(refreshButton()).toBeDisabled()

      expect(
        screen.queryByRole('table', {
          hidden: true,
        }),
      ).not.toBeInTheDocument()
    } finally {
      pending.release()
    }

    await waitForReady()

    expect(pageSizeSelect()).toBeEnabled()
    expect(refreshButton()).toBeEnabled()
  })

  it('keeps history usable while statistics are loading', async () => {
    const pending = deferred()

    server.use(
      http.get(
        STATISTICS_URL,
        async ({ request }) => {
          statisticsRequests(
            request.headers.get('Authorization'),
          )

          await pending.promise

          return HttpResponse.json(STATISTICS)
        },
      ),
    )

    renderHistory()

    try {
      await waitForHistory()

      expect(
        screen.getByText('Loading statistics...'),
      ).toBeInTheDocument()

      expect(getTableRows()).toHaveLength(5)

      expect(pageSizeSelect()).toBeEnabled()
      expect(refreshButton()).toBeDisabled()

      expect(
        paginationButton('Next page'),
      ).toBeEnabled()
    } finally {
      pending.release()
    }

    await waitForReady()

    expect(refreshButton()).toBeEnabled()
  })

  it('removes stale rows while loading a new page', async () => {
    const { user } = renderHistory()

    await waitForReady()

    const pending = deferred()

    server.use(
      http.get(
        HISTORY_URL,
        async ({ request }) => {
          const { page, size } =
            recordHistoryRequest(request)

          await pending.promise

          return HttpResponse.json(
            createHistory(page, size),
          )
        },
      ),
    )

    try {
      await user.click(
        paginationButton('Next page'),
      )

      expect(
        screen.getByText(
          'Loading operation history...',
        ),
      ).toBeInTheDocument()

      expect(
        screen.queryByRole('table', {
          hidden: true,
        }),
      ).not.toBeInTheDocument()

      expectStatistic('Total Operations', '12')

      expect(
        statisticsRequests,
      ).toHaveBeenCalledTimes(1)
    } finally {
      pending.release()
    }

    await waitForPage(2, 3)

    expect(
      within(getTableRows()[0]).getByText('#7'),
    ).toBeInTheDocument()
  })
})

describe('Independent failures and recovery', () => {
  it('preserves history when the statistics API fails', async () => {
    server.use(
      http.get(STATISTICS_URL, () => {
        return HttpResponse.json(
          {
            code: 'INTERNAL_SERVER_ERROR',
            message: 'Unable to load statistics.',
          },
          { status: 500 },
        )
      }),
    )

    renderHistory()

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Unable to load statistics.',
    )

    await waitForHistory()

    expect(getTableRows()).toHaveLength(5)

    expect(
      paginationButton('Next page'),
    ).toBeEnabled()

    expect(
      screen.getByRole('button', {
        name: 'Try again',
      }),
    ).toBeEnabled()
  })

  it('preserves statistics when the history API fails', async () => {
    server.use(
      http.get(HISTORY_URL, () => {
        return HttpResponse.json(
          {
            reason: 'Bad Gateway',
          },
          { status: 502 },
        )
      }),
    )

    renderHistory()

    const alert = await screen.findByRole('alert')

    expect(alert).toHaveTextContent(
      'Unable to load operation history',
    )

    expect(alert).toHaveTextContent(
      'The request failed with HTTP status 502.',
    )

    await screen.findByRole('heading', {
      name: 'Total Operations',
    })

    expectStatistic('Total Operations', '12')

    expect(
      screen.queryByRole('table', {
        hidden: true,
      }),
    ).not.toBeInTheDocument()
  })

  it('recovers from an API failure when retrying', async () => {
    server.use(
      http.get(HISTORY_URL, () => {
        return HttpResponse.json(
          {
            code: 'INTERNAL_SERVER_ERROR',
            message: 'Temporary history failure.',
          },
          { status: 500 },
        )
      }),
    )

    const { user } = renderHistory()

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Temporary history failure.',
    )

    await screen.findByRole('heading', {
      name: 'Total Operations',
    })

    server.use(
      statisticsHandler(),
      historyHandler(),
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Try again',
      }),
    )

    await waitForReady()

    expect(
      screen.queryByRole('alert'),
    ).not.toBeInTheDocument()

    expect(getTableRows()).toHaveLength(5)

    expect(
      statisticsRequests,
    ).toHaveBeenCalledTimes(2)
  })

  it('refreshes statistics and history while preserving the selected page', async () => {
    const { user } = renderHistory()

    await waitForReady()

    await user.click(
      paginationButton('Next page'),
    )

    await waitForPage(2, 3)

    server.use(
      statisticsHandler({
        totalOperations: 13,
        encryptionCount: 9,
        decryptionCount: 4,
      }),

      historyHandler(13),
    )

    await user.click(refreshButton())

    await waitForPage(2, 3)

    await waitFor(() => {
      expectStatistic('Total Operations', '13')
    })

    expectStatistic('Encryptions', '9')
    expectStatistic('Decryptions', '4')

    expect(
      within(getTableRows()[0]).getByText('#8'),
    ).toBeInTheDocument()

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${TEST_ACCESS_TOKEN}`,
      '1',
      '5',
    )

    expect(
      historyRequests,
    ).toHaveBeenCalledTimes(3)

    expect(
      statisticsRequests,
    ).toHaveBeenCalledTimes(2)
  })
})

describe('Authentication and request lifecycle', () => {
  const incompleteSessions: {
    name: string
    overrides: Partial<AuthContextValue>
  }[] = [
    {
      name: 'missing access token',
      overrides: {
        accessToken: null,
        isAuthenticated: false,
      },
    },
    {
      name: 'missing user profile',
      overrides: {
        user: null,
        isAuthenticated: false,
      },
    },
  ]

  it.each(incompleteSessions)(
    'does not render history with $name',
    ({ overrides }) => {
      renderHistory(overrides)

      expect(
        screen.queryByRole('heading', {
          name: 'Operation History',
        }),
      ).not.toBeInTheDocument()

      expect(
        statisticsRequests,
      ).not.toHaveBeenCalled()

      expect(
        historyRequests,
      ).not.toHaveBeenCalled()
    },
  )

  it('aborts pending requests when the page is unmounted', async () => {
    const pending = deferred()

    const getSpy = vi.spyOn(apiClient, 'get')

    server.use(
      http.get(
        STATISTICS_URL,
        async ({ request }) => {
          statisticsRequests(
            request.headers.get('Authorization'),
          )

          await pending.promise

          return HttpResponse.json(STATISTICS)
        },
      ),

      http.get(
        HISTORY_URL,
        async ({ request }) => {
          const { page, size } =
            recordHistoryRequest(request)

          await pending.promise

          return HttpResponse.json(
            createHistory(page, size),
          )
        },
      ),
    )

    const { unmount } = renderHistory()

    try {
      await waitFor(() => {
        expect(
          statisticsRequests,
        ).toHaveBeenCalledTimes(1)

        expect(
          historyRequests,
        ).toHaveBeenCalledTimes(1)
      })

      const signals = getSpy.mock.calls.map(
        ([, config]) => config?.signal,
      )

      expect(signals).toHaveLength(2)

      for (const signal of signals) {
        expect(signal).toBeDefined()
        expect(signal?.aborted).toBe(false)
      }

      unmount()

      for (const signal of signals) {
        expect(signal?.aborted).toBe(true)
      }
    } finally {
      pending.release()
    }
  })

  it('resets history and pagination when the authenticated session changes', async () => {
    const {
      user,
      auth,
      rerender,
    } = renderHistory()

    await waitForReady()

    await user.selectOptions(
      pageSizeSelect(),
      '10',
    )

    await waitForPage(1, 2)

    await user.click(
      paginationButton('Next page'),
    )

    await waitForPage(2, 2)

    expect(pageSizeSelect()).toHaveValue('10')

    expect(getTableRows()).toHaveLength(2)

    server.use(
      statisticsHandler(EMPTY_STATISTICS),
      historyHandler(0),
    )

    const newToken = 'another-history-test-token'

    const newAuth: AuthContextValue = {
      ...auth,
      accessToken: newToken,

      user: {
        ...TEST_USER,
        id: 2,
        username: 'another_history_user',
      },
    }

    rerender(historyTree(newAuth))

    expect(
      screen.queryByRole('table', {
        hidden: true,
      }),
    ).not.toBeInTheDocument()

    expect(pageSizeSelect()).toHaveValue('5')

    await screen.findByRole('heading', {
      name: 'No operations yet',
    })

    await screen.findByRole('heading', {
      name: 'Total Operations',
    })

    expectStatistic('Total Operations', '0')

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${newToken}`,
      '0',
      '5',
    )

    expect(
      statisticsRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${newToken}`,
    )
  })
})