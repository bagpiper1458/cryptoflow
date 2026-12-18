import {
  expect,
  test,
} from '@playwright/test'

import {
  startWorkspace,
  seedOperations,
  getHistory,
  expectStatistics,
  openHistory,
  waitForHistoryPage,
  expectOperationRows,
  SEED_PLAINTEXT,
  SEED_AAD,
} from './helpers/operations.ts'

import {
  TEST_KEY,
} from './helpers/crypto.ts'

test.describe('Dashboard', () => {
  test('renders the empty dashboard for a new user', async ({
    page,
    request,
  }) => {
    await startWorkspace(
      page,
      request,
    )

    await expectStatistics(
      page,
      0,
      0,
      0,
    )

    await expect(
      page.getByText('No operations yet', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText('No recent activity', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText('Backend connected', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('link', {
        name: 'Start encrypting',
      }),
    ).toHaveAttribute('href', '/encrypt')
  })

  test('displays accurate statistics and operation distribution', async ({
    page,
    request,
  }) => {
    await startWorkspace(
      page,
      request,
      4,
      2,
    )

    await expectStatistics(
      page,
      6,
      4,
      2,
    )

    await expect(
      page.getByRole('heading', {
        name: 'Operation Distribution',
      }),
    ).toBeVisible()

    await expect(
      page.getByText('66.7%', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText('33.3%', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText('No operations yet', {
        exact: true,
      }),
    ).toHaveCount(0)
  })

  test('shows the five most recent operations in backend order', async ({
    page,
    request,
  }) => {
    const { operations } =
      await startWorkspace(
        page,
        request,
        4,
        2,
      )

    expect(operations).toHaveLength(6)

    const recentOperations = page.getByText(
      /^Operation #\d+$/,
    )

    await expect(recentOperations)
      .toHaveCount(5)

    await expect(recentOperations)
      .toHaveText(
        operations.slice(0, 5).map(
          (operation) =>
            `Operation #${operation.id}`,
        ),
      )

    // Validate newest-to-oldest ordering.
    for (
      let index = 1;
      index < operations.length;
      index++
    ) {
      expect(
        new Date(
          operations[index - 1].createdAt,
        ).getTime(),
      ).toBeGreaterThanOrEqual(
        new Date(
          operations[index].createdAt,
        ).getTime(),
      )
    }

    await expect(
      page.getByRole('link', {
        name: 'View all',
        exact: true,
      }),
    ).toHaveAttribute('href', '/history')
  })

  test('refreshes dashboard statistics after a new operation', async ({
    page,
    request,
  }) => {
    const { accessToken } =
      await startWorkspace(
        page,
        request,
        2,
        1,
      )

    await expectStatistics(
      page,
      3,
      2,
      1,
    )

    await seedOperations(
      request,
      accessToken,
      1,
      0,
    )

    await page.getByRole('button', {
      name: 'Refresh',
      exact: true,
    }).click()

    await expectStatistics(
      page,
      4,
      3,
      1,
    )

    const history = await getHistory(
      request,
      accessToken,
    )

    await expect(
      page.getByText(/^Operation #\d+$/),
    ).toHaveText(
      history.operations.map(
        (operation) =>
          `Operation #${operation.id}`,
      ),
    )
  })
})

test.describe('Operation History', () => {
  test('renders empty history without pagination', async ({
    page,
    request,
  }) => {
    await startWorkspace(page, request)

    const history = await openHistory(page)

    expect(history.totalElements).toBe(0)
    expect(history.operations).toHaveLength(0)

    await expectStatistics(
      page,
      0,
      0,
      0,
    )

    await expect(
      page.getByRole('heading', {
        name: 'No operations yet',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('navigation', {
        name: 'Operation history pagination',
      }),
    ).toHaveCount(0)

    await expect(
      page.getByRole('link', {
        name: 'Start encrypting',
      }),
    ).toHaveAttribute('href', '/encrypt')
  })

  test('renders the first server-side history page and statistics', async ({
    page,
    request,
  }) => {
    const { operations } =
      await startWorkspace(
        page,
        request,
        8,
        4,
      )

    const history = await openHistory(page)

    expect(history.totalElements).toBe(12)
    expect(history.totalPages).toBe(3)
    expect(history.hasNext).toBe(true)

    await expectStatistics(
      page,
      12,
      8,
      4,
    )

    await expectOperationRows(
      page,
      operations.slice(0, 5),
    )

    await expect(
      page.getByLabel('Rows per page'),
    ).toHaveValue('5')

    await expect(
      page.getByText('Page 1 of 3', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'First page',
      }),
    ).toBeDisabled()

    await expect(
      page.getByRole('button', {
        name: 'Previous page',
      }),
    ).toBeDisabled()
  })

  test('navigates between next and previous pages', async ({
    page,
    request,
  }) => {
    const { operations } =
      await startWorkspace(
        page,
        request,
        8,
        4,
      )

    await openHistory(page)

    const nextPage = await waitForHistoryPage(
      page,
      1,
      5,
      () => page.getByRole('button', {
        name: 'Next page',
      }).click(),
    )

    expect(nextPage.totalElements).toBe(12)

    await expectOperationRows(
      page,
      operations.slice(5, 10),
    )

    await expect(
      page.getByText('Page 2 of 3', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'Page 2',
        exact: true,
      }),
    ).toHaveAttribute(
      'aria-current',
      'page',
    )

    await waitForHistoryPage(
      page,
      0,
      5,
      () => page.getByRole('button', {
        name: 'Previous page',
      }).click(),
    )

    await expectOperationRows(
      page,
      operations.slice(0, 5),
    )
  })

  test('supports direct, last and first page navigation', async ({
    page,
    request,
  }) => {
    const { operations } =
      await startWorkspace(
        page,
        request,
        8,
        4,
      )

    await openHistory(page)

    await waitForHistoryPage(
      page,
      1,
      5,
      () => page.getByRole('button', {
        name: 'Page 2',
        exact: true,
      }).click(),
    )

    await expectOperationRows(
      page,
      operations.slice(5, 10),
    )

    const lastPage = await waitForHistoryPage(
      page,
      2,
      5,
      () => page.getByRole('button', {
        name: 'Last accessible page',
      }).click(),
    )

    expect(lastPage.hasNext).toBe(false)

    await expectOperationRows(
      page,
      operations.slice(10),
    )

    await expect(
      page.getByText('Page 3 of 3', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'Next page',
      }),
    ).toBeDisabled()

    await expect(
      page.getByRole('button', {
        name: 'Last accessible page',
      }),
    ).toBeDisabled()

    await waitForHistoryPage(
      page,
      0,
      5,
      () => page.getByRole('button', {
        name: 'First page',
      }).click(),
    )

    await expectOperationRows(
      page,
      operations.slice(0, 5),
    )
  })

  test('resets the page index when the page size changes', async ({
    page,
    request,
  }) => {
    const { operations } =
      await startWorkspace(
        page,
        request,
        8,
        4,
      )

    await openHistory(page)

    await waitForHistoryPage(
      page,
      1,
      5,
      () => page.getByRole('button', {
        name: 'Next page',
      }).click(),
    )

    const pageSize = page.getByLabel(
      'Rows per page',
    )

    const resizedHistory =
      await waitForHistoryPage(
        page,
        0,
        10,
        async () => {
          await pageSize.selectOption('10')
        },
      )

    expect(resizedHistory.totalPages).toBe(2)

    await expectOperationRows(
      page,
      operations.slice(0, 10),
    )

    await expect(
      page.getByText('Page 1 of 2', {
        exact: true,
      }),
    ).toBeVisible()

    const allHistory =
      await waitForHistoryPage(
        page,
        0,
        20,
        async () => {
          await pageSize.selectOption('20')
        },
      )

    expect(allHistory.totalPages).toBe(1)
    expect(allHistory.hasNext).toBe(false)

    await expectOperationRows(
      page,
      operations,
    )

    await expect(
      page.getByText('Page 1 of 1', {
        exact: true,
      }),
    ).toBeVisible()
  })

  test('refreshes history and statistics while preserving the current page', async ({
    page,
    request,
  }) => {
    const { accessToken } =
      await startWorkspace(
        page,
        request,
        8,
        4,
      )

    await openHistory(page)

    await waitForHistoryPage(
      page,
      1,
      5,
      () => page.getByRole('button', {
        name: 'Next page',
      }).click(),
    )

    await seedOperations(
      request,
      accessToken,
      1,
      0,
    )

    const refreshedHistory =
      await waitForHistoryPage(
        page,
        1,
        5,
        () => page.getByRole('button', {
          name: 'Refresh',
          exact: true,
        }).click(),
      )

    expect(
      refreshedHistory.totalElements,
    ).toBe(13)

    expect(refreshedHistory.page).toBe(1)

    const allHistory = await getHistory(
      request,
      accessToken,
    )

    await expectOperationRows(
      page,
      allHistory.operations.slice(5, 10),
    )

    await expectStatistics(
      page,
      13,
      9,
      4,
    )

    await expect(
      page.getByText('Page 2 of 3', {
        exact: true,
      }),
    ).toBeVisible()
  })
})

test.describe('Dashboard and History Integration', () => {
  test('opens operation history from dashboard recent activity', async ({
    page,
    request,
  }) => {
    const { operations } =
      await startWorkspace(
        page,
        request,
        4,
        2,
      )

    await expectStatistics(
      page,
      6,
      4,
      2,
    )

    const history = await waitForHistoryPage(
      page,
      0,
      5,
      () => page.getByRole('link', {
        name: 'View all',
        exact: true,
      }).click(),
    )

    await expect(page).toHaveURL(
      /\/history$/,
    )

    await expect(
      page.getByRole('heading', {
        name: 'Operation History',
        exact: true,
      }),
    ).toBeVisible()

    expect(history.totalElements).toBe(6)

    await expectOperationRows(
      page,
      operations.slice(0, 5),
    )

    await expectStatistics(
      page,
      6,
      4,
      2,
    )
  })

  test('exposes only operation metadata in history responses and the UI', async ({
    page,
    request,
  }) => {
    await startWorkspace(
      page,
      request,
      2,
      1,
    )

    const history = await openHistory(page)

    expect(history.operations).toHaveLength(3)

    for (const operation of history.operations) {
      expect(
        Object.keys(operation).sort(),
      ).toEqual([
        'createdAt',
        'id',
        'operationType',
      ])

      expect(operation.id).toBeGreaterThan(0)

      expect([
        'ENCRYPT',
        'DECRYPT',
      ]).toContain(operation.operationType)

      expect(
        Number.isNaN(
          Date.parse(operation.createdAt),
        ),
      ).toBe(false)
    }

    await expectOperationRows(
      page,
      history.operations,
    )

    const main = page.getByRole('main')

    await expect(main).not.toContainText(
      TEST_KEY,
    )

    await expect(main).not.toContainText(
      SEED_PLAINTEXT,
    )

    await expect(main).not.toContainText(
      SEED_AAD,
    )

    await expect(
      page.getByText(
        'Privacy-conscious operation history',
        {
          exact: true,
        },
      ),
    ).toBeVisible()
  })
})