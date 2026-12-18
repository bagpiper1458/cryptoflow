// @vitest-environment jsdom

import '../test/setup'

import type { ReactNode } from 'react'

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

import DashboardPage from './DashboardPage'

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

// Mock chart rendering only.
// Preserve the real distribution logic and data.
vi.mock('recharts', () => ({
  ResponsiveContainer: ({
    children,
  }: {
    children: ReactNode
  }) => <div>{children}</div>,

  PieChart: ({
    children,
  }: {
    children: ReactNode
  }) => <div>{children}</div>,

  Pie: ({
    data,
  }: {
    data: {
      name: string
      value: number
      fill: string
    }[]
  }) => (
    <div data-testid="dashboard-pie-data">
      {JSON.stringify(data)}
    </div>
  ),

  Tooltip: () => null,
}))

const STATISTICS_URL =
  `${API_BASE_URL}/crypto/statistics`

const HISTORY_URL =
  `${API_BASE_URL}/crypto/operations`

const STATISTICS: OperationStatisticsResponse = {
  totalOperations: 6,
  encryptionCount: 4,
  decryptionCount: 2,
}

const EMPTY_STATISTICS: OperationStatisticsResponse = {
  totalOperations: 0,
  encryptionCount: 0,
  decryptionCount: 0,
}

const RECENT_OPERATIONS: OperationResponse[] = [
  {
    id: 6,
    operationType: 'DECRYPT',
    createdAt: '2026-12-18T10:06:00Z',
  },
  {
    id: 5,
    operationType: 'ENCRYPT',
    createdAt: '2026-12-18T10:05:00Z',
  },
  {
    id: 4,
    operationType: 'DECRYPT',
    createdAt: '2026-12-18T10:04:00Z',
  },
  {
    id: 3,
    operationType: 'ENCRYPT',
    createdAt: '2026-12-18T10:03:00Z',
  },
  {
    id: 2,
    operationType: 'ENCRYPT',
    createdAt: '2026-12-18T10:02:00Z',
  },
]

const statisticsRequests = vi.fn()
const historyRequests = vi.fn()

function createHistory(
  operations = RECENT_OPERATIONS,
  totalElements = 6,
): OperationHistoryResponse {
  return {
    operations,
    page: 0,
    size: 5,
    totalElements,
    totalPages: Math.ceil(totalElements / 5),
    hasNext: totalElements > 5,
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

function historyHandler(
  data = createHistory(),
) {
  return http.get(
    HISTORY_URL,
    ({ request }) => {
      const url = new URL(request.url)

      historyRequests(
        request.headers.get('Authorization'),
        url.searchParams.get('page'),
        url.searchParams.get('size'),
      )

      return HttpResponse.json(data)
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

function dashboardTree(
  auth: AuthContextValue,
) {
  return (
    <MemoryRouter initialEntries={['/dashboard']}>
      <AuthContext.Provider value={auth}>
        <DashboardPage />
      </AuthContext.Provider>
    </MemoryRouter>
  )
}

function renderDashboard(
  overrides: Partial<AuthContextValue> = {},
) {
  const user = userEvent.setup()
  const auth = createAuth(overrides)

  const result = render(dashboardTree(auth))

  return {
    user,
    auth,
    ...result,
  }
}

async function waitForDashboard() {
  await screen.findByRole('heading', {
    name: 'Total Operations',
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

function getSection(title: string) {
  const section = screen.getByRole('heading', {
    name: title,
  }).closest('section')

  if (!section) {
    throw new Error(`Missing dashboard section: ${title}`)
  }

  return within(section)
}

function deferred() {
  let release = () => {}

  const promise = new Promise<void>((resolve) => {
    release = resolve
  })

  return {
    promise,
    release,
  }
}

describe('Dashboard rendering and API integration', () => {
  it('renders the dashboard, welcome message and navigation', async () => {
    renderDashboard()

    expect(
      screen.getByRole('heading', {
        name: 'Dashboard',
      }),
    ).toBeInTheDocument()

    expect(
      screen.getByText(
        `Welcome back, ${TEST_USER.username}.`,
        { exact: false },
      ),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('link', {
        name: 'Encrypt Data',
      }),
    ).toHaveAttribute('href', '/encrypt')

    expect(
      screen.getByRole('link', {
        name: 'Decrypt Data',
      }),
    ).toHaveAttribute('href', '/decrypt')

    await waitForDashboard()

    expect(
      await screen.findByText('Backend connected'),
    ).toBeInTheDocument()

    expect(
      screen.getByRole('link', {
        name: 'View all',
      }),
    ).toHaveAttribute('href', '/history')
  })

  it('requests statistics and the latest five operations with authentication', async () => {
    renderDashboard()

    await waitForDashboard()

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

  it('displays the correct statistics card values', async () => {
    renderDashboard()

    await waitForDashboard()

    expectStatistic('Total Operations', '6')
    expectStatistic('Encryptions', '4')
    expectStatistic('Decryptions', '2')
  })

  it('calculates percentages and passes correct data to the chart', async () => {
    renderDashboard()

    await waitForDashboard()

    const distribution = getSection(
      'Operation Distribution',
    )

    expect(
      distribution.getByText('66.7%'),
    ).toBeInTheDocument()

    expect(
      distribution.getByText('33.3%'),
    ).toBeInTheDocument()

    expect(
      distribution.getByText('Encryption'),
    ).toBeInTheDocument()

    expect(
      distribution.getByText('Decryption'),
    ).toBeInTheDocument()

    expect(
      distribution.getByTestId(
        'dashboard-pie-data',
      ).textContent,
    ).toBe(
      JSON.stringify([
        {
          name: 'Encryption',
          value: 4,
          fill: '#38bdf8',
        },
        {
          name: 'Decryption',
          value: 2,
          fill: '#a78bfa',
        },
      ]),
    )
  })

  it('excludes zero-value chart segments', async () => {
    const encryptionOnlyOperations =
      RECENT_OPERATIONS.map(
        (operation): OperationResponse => ({
          ...operation,
          operationType: 'ENCRYPT',
        }),
      )

    server.use(
      statisticsHandler({
        totalOperations: 6,
        encryptionCount: 6,
        decryptionCount: 0,
      }),

      historyHandler(
        createHistory(encryptionOnlyOperations, 6),
      ),
    )

    renderDashboard()

    await waitForDashboard()

    const distribution = getSection(
      'Operation Distribution',
    )

    expect(
      distribution.getByText('100.0%'),
    ).toBeInTheDocument()

    expect(
      distribution.getByText('0.0%'),
    ).toBeInTheDocument()

    expect(
      distribution.getByTestId(
        'dashboard-pie-data',
      ).textContent,
    ).toBe(
      JSON.stringify([
        {
          name: 'Encryption',
          value: 6,
          fill: '#38bdf8',
        },
      ]),
    )
  })

  it('renders recent operations in the order returned by the backend', async () => {
    renderDashboard()

    await waitForDashboard()

    const recentActivity = getSection(
      'Recent Activity',
    )

    const rows =
      recentActivity.getAllByRole('listitem')

    expect(rows).toHaveLength(5)

    RECENT_OPERATIONS.forEach((operation, index) => {
      expect(
        within(rows[index]).getByText(
          `Operation #${operation.id}`,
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

    expect(
      recentActivity.queryByText('Operation #1'),
    ).not.toBeInTheDocument()
  })

  it('renders empty statistics and empty activity states', async () => {
    server.use(
      statisticsHandler(EMPTY_STATISTICS),

      historyHandler(
        createHistory([], 0),
      ),
    )

    renderDashboard()

    await waitForDashboard()

    expectStatistic('Total Operations', '0')
    expectStatistic('Encryptions', '0')
    expectStatistic('Decryptions', '0')

    expect(
      screen.getByText('No operations yet'),
    ).toBeInTheDocument()

    expect(
      screen.getByText('No recent activity'),
    ).toBeInTheDocument()

    expect(
      screen.queryByTestId('dashboard-pie-data'),
    ).not.toBeInTheDocument()

    expect(
      screen.queryAllByRole('listitem'),
    ).toHaveLength(0)

    expect(
      screen.getByRole('link', {
        name: 'Start encrypting',
      }),
    ).toHaveAttribute('href', '/encrypt')
  })
})

describe('Dashboard authentication requirements', () => {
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
    'does not render the dashboard with $name',
    ({ overrides }) => {
      renderDashboard(overrides)

      expect(
        screen.queryByRole('heading', {
          name: 'Dashboard',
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
})

describe('Dashboard loading and refresh', () => {
  it('keeps the loading state until both requests complete', async () => {
    const pendingHistory = deferred()

    server.use(
      http.get(
        HISTORY_URL,
        async ({ request }) => {
          const url = new URL(request.url)

          historyRequests(
            request.headers.get('Authorization'),
            url.searchParams.get('page'),
            url.searchParams.get('size'),
          )

          await pendingHistory.promise

          return HttpResponse.json(createHistory())
        },
      ),
    )

    renderDashboard()

    try {
      await waitFor(() => {
        expect(
          statisticsRequests,
        ).toHaveBeenCalledTimes(1)

        expect(
          historyRequests,
        ).toHaveBeenCalledTimes(1)
      })

      expect(
        screen.getByText('Loading dashboard...'),
      ).toBeInTheDocument()

      expect(
        screen.getByRole('button', {
          name: 'Refresh',
        }),
      ).toBeDisabled()

      expect(
        screen.queryByRole('heading', {
          name: 'Total Operations',
        }),
      ).not.toBeInTheDocument()
    } finally {
      pendingHistory.release()
    }

    await waitForDashboard()

    expect(
      screen.queryByText('Loading dashboard...'),
    ).not.toBeInTheDocument()

    expect(
      screen.getByRole('button', {
        name: 'Refresh',
      }),
    ).toBeEnabled()
  })

  it('refreshes statistics and recent activity', async () => {
    const { user } = renderDashboard()

    await waitForDashboard()

    expectStatistic('Total Operations', '6')

    const updatedOperations: OperationResponse[] = [
      {
        id: 12,
        operationType: 'ENCRYPT',
        createdAt: '2026-12-18T11:00:00Z',
      },
      ...RECENT_OPERATIONS.slice(0, 4),
    ]

    server.use(
      statisticsHandler({
        totalOperations: 12,
        encryptionCount: 9,
        decryptionCount: 3,
      }),

      historyHandler(
        createHistory(updatedOperations, 12),
      ),
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Refresh',
      }),
    )

    expect(
      await screen.findByText('Operation #12'),
    ).toBeInTheDocument()

    expectStatistic('Total Operations', '12')
    expectStatistic('Encryptions', '9')
    expectStatistic('Decryptions', '3')

    expect(
      statisticsRequests,
    ).toHaveBeenCalledTimes(2)

    expect(
      historyRequests,
    ).toHaveBeenCalledTimes(2)

    expect(
      screen.getByRole('button', {
        name: 'Refresh',
      }),
    ).toBeEnabled()
  })
})

describe('Dashboard error handling and recovery', () => {
  it('displays an error when the statistics API fails', async () => {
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

    renderDashboard()

    const alert = await screen.findByRole('alert')

    expect(alert).toHaveTextContent(
      'Unable to load dashboard',
    )

    expect(alert).toHaveTextContent(
      'Unable to load statistics.',
    )

    expect(
      screen.getByRole('button', {
        name: 'Try again',
      }),
    ).toBeEnabled()

    expect(
      screen.queryByRole('heading', {
        name: 'Total Operations',
      }),
    ).not.toBeInTheDocument()
  })

  it('displays an HTTP error when operation history fails', async () => {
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

    renderDashboard()

    const alert = await screen.findByRole('alert')

    expect(alert).toHaveTextContent(
      'The request failed with HTTP status 502.',
    )

    expect(
      screen.queryByRole('heading', {
        name: 'Recent Activity',
      }),
    ).not.toBeInTheDocument()
  })

  it('recovers successfully when retrying failed requests', async () => {
    server.use(
      http.get(STATISTICS_URL, () => {
        return HttpResponse.json(
          {
            code: 'INTERNAL_SERVER_ERROR',
            message: 'Temporary backend failure.',
          },
          { status: 500 },
        )
      }),
    )

    const { user } = renderDashboard()

    expect(
      await screen.findByRole('alert'),
    ).toHaveTextContent(
      'Temporary backend failure.',
    )

    server.use(
      statisticsHandler(),
      historyHandler(),
    )

    await user.click(
      screen.getByRole('button', {
        name: 'Try again',
      }),
    )

    await waitForDashboard()

    expectStatistic('Total Operations', '6')

    expect(
      screen.queryByRole('alert'),
    ).not.toBeInTheDocument()

    expect(
      screen.getByText('Operation #6'),
    ).toBeInTheDocument()
  })
})

describe('Dashboard request and session lifecycle', () => {
  it('aborts pending dashboard requests on unmount', async () => {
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
          const url = new URL(request.url)

          historyRequests(
            request.headers.get('Authorization'),
            url.searchParams.get('page'),
            url.searchParams.get('size'),
          )

          await pending.promise

          return HttpResponse.json(createHistory())
        },
      ),
    )

    const { unmount } = renderDashboard()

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

  it('clears previous dashboard data when the authenticated session changes', async () => {
    const { rerender, auth } = renderDashboard()

    await waitForDashboard()

    expectStatistic('Total Operations', '6')

    expect(
      screen.getByText('Operation #6'),
    ).toBeInTheDocument()

    server.use(
      statisticsHandler(EMPTY_STATISTICS),

      historyHandler(
        createHistory([], 0),
      ),
    )

    const newToken = 'another-test-access-token'

    const newAuth: AuthContextValue = {
      ...auth,
      accessToken: newToken,
      user: {
        ...TEST_USER,
        id: 2,
        username: 'another_test_user',
      },
    }

    rerender(dashboardTree(newAuth))

    expect(
      screen.queryByText('Operation #6'),
    ).not.toBeInTheDocument()

    expect(
      screen.getByText(
        'Welcome back, another_test_user.',
        { exact: false },
      ),
    ).toBeInTheDocument()

    expect(
      await screen.findByText('No recent activity'),
    ).toBeInTheDocument()

    expectStatistic('Total Operations', '0')

    expect(
      statisticsRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${newToken}`,
    )

    expect(
      historyRequests,
    ).toHaveBeenLastCalledWith(
      `Bearer ${newToken}`,
      '0',
      '5',
    )
  })
})