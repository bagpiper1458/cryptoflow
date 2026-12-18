import { Buffer } from 'node:buffer'

import {
  expect,
  test,
  type APIRequestContext,
} from '@playwright/test'

import {
  registerTestUser,
  loginThroughUI,
} from './helpers/auth.ts'

import {
  TEST_KEY,
  getStatistics,
  openCryptoPage,
  encryptThroughUI,
} from './helpers/crypto.ts'

import {
  startWorkspace,
  seedOperations,
  getHistory,
  openHistory,
  expectStatistics,
  expectOperationRows,
  type Operation,
} from './helpers/operations.ts'

async function createApiUser(
  request: APIRequestContext,
  encryptionCount = 0,
  decryptionCount = 0,
) {
  const credentials =
    await registerTestUser(request)

  const response = await request.post(
    '/api/v1/auth/login',
    {
      data: credentials,
    },
  )

  expect(response.status()).toBe(200)

  const session: {
    accessToken: string
  } = await response.json()

  await seedOperations(
    request,
    session.accessToken,
    encryptionCount,
    decryptionCount,
  )

  const history = await getHistory(
    request,
    session.accessToken,
  )

  return {
    credentials,
    accessToken: session.accessToken,
    operations: history.operations,
  }
}

function expectDisjointOperations(
  first: Operation[],
  second: Operation[],
): void {
  const firstIds = new Set(
    first.map((operation) => operation.id),
  )

  expect(
    second.every(
      (operation) =>
        !firstIds.has(operation.id),
    ),
  ).toBe(true)
}

test.describe('API User Isolation', () => {
  test('isolates operation history and statistics between users', async ({
    request,
  }) => {
    const userA = await createApiUser(
      request,
      4,
      2,
    )

    const userB = await createApiUser(
      request,
      1,
      0,
    )

    expect(
      userA.credentials.username,
    ).not.toBe(
      userB.credentials.username,
    )

    expect(
      await getStatistics(
        request,
        userA.accessToken,
      ),
    ).toEqual({
      totalOperations: 6,
      encryptionCount: 4,
      decryptionCount: 2,
    })

    expect(
      await getStatistics(
        request,
        userB.accessToken,
      ),
    ).toEqual({
      totalOperations: 1,
      encryptionCount: 1,
      decryptionCount: 0,
    })

    const historyA = await getHistory(
      request,
      userA.accessToken,
    )

    const historyB = await getHistory(
      request,
      userB.accessToken,
    )

    expect(historyA.totalElements).toBe(6)
    expect(historyB.totalElements).toBe(1)

    expect(historyA.operations)
      .toEqual(userA.operations)

    expect(historyB.operations)
      .toEqual(userB.operations)

    expectDisjointOperations(
      historyA.operations,
      historyB.operations,
    )
  })

  test('does not expose existing operations to a newly registered user', async ({
    request,
  }) => {
    const userA = await createApiUser(
      request,
      3,
      2,
    )

    const userB = await createApiUser(
      request,
    )

    expect(
      await getStatistics(
        request,
        userB.accessToken,
      ),
    ).toEqual({
      totalOperations: 0,
      encryptionCount: 0,
      decryptionCount: 0,
    })

    const historyB = await getHistory(
      request,
      userB.accessToken,
      0,
      5,
    )

    expect(historyB.totalElements).toBe(0)
    expect(historyB.totalPages).toBe(0)
    expect(historyB.hasNext).toBe(false)
    expect(historyB.operations).toHaveLength(0)

    // Verify the existing user's data is intact.
    expect(
      await getStatistics(
        request,
        userA.accessToken,
      ),
    ).toEqual({
      totalOperations: 5,
      encryptionCount: 3,
      decryptionCount: 2,
    })

    const historyA = await getHistory(
      request,
      userA.accessToken,
    )

    expect(historyA.operations)
      .toEqual(userA.operations)
  })

  test('applies server-side pagination only to the authenticated user', async ({
    request,
  }) => {
    const userA = await createApiUser(
      request,
      4,
      1,
    )

    const userB = await createApiUser(
      request,
      5,
      2,
    )

    const firstPage = await getHistory(
      request,
      userB.accessToken,
      0,
      5,
    )

    const secondPage = await getHistory(
      request,
      userB.accessToken,
      1,
      5,
    )

    expect(firstPage.page).toBe(0)
    expect(firstPage.size).toBe(5)
    expect(firstPage.totalElements).toBe(7)
    expect(firstPage.totalPages).toBe(2)
    expect(firstPage.hasNext).toBe(true)

    expect(
      firstPage.operations,
    ).toHaveLength(5)

    expect(secondPage.page).toBe(1)
    expect(secondPage.size).toBe(5)
    expect(secondPage.totalElements).toBe(7)
    expect(secondPage.totalPages).toBe(2)
    expect(secondPage.hasNext).toBe(false)

    expect(
      secondPage.operations,
    ).toHaveLength(2)

    const combinedOperations = [
      ...firstPage.operations,
      ...secondPage.operations,
    ]

    expect(combinedOperations)
      .toEqual(userB.operations)

    expect(
      new Set(
        combinedOperations.map(
          (operation) => operation.id,
        ),
      ).size,
    ).toBe(7)

    expectDisjointOperations(
      userA.operations,
      combinedOperations,
    )
  })
})

test.describe('Browser User Isolation', () => {
  test('replaces dashboard and history data when switching accounts', async ({
    page,
    request,
  }) => {
    const userA = await startWorkspace(
      page,
      request,
      3,
      2,
    )

    const userB = await createApiUser(
      request,
      1,
      1,
    )

    await expectStatistics(
      page,
      5,
      3,
      2,
    )

    await openHistory(page)

    await expectOperationRows(
      page,
      userA.operations,
    )

    await page.getByRole('button', {
      name: 'Log out',
    }).click()

    await expect(page).toHaveURL(
      /\/login$/,
    )

    await loginThroughUI(
      page,
      userB.credentials,
    )

    await expectStatistics(
      page,
      2,
      1,
      1,
    )

    await expect(
      page.getByText(
        userA.credentials.username,
        {
          exact: true,
        },
      ),
    ).toHaveCount(0)

    await expect(
      page.getByText(
        userB.credentials.username,
        {
          exact: true,
        },
      ),
    ).toBeVisible()

    await expect(
      page.getByText(/^Operation #\d+$/),
    ).toHaveText(
      userB.operations.map(
        (operation) =>
          `Operation #${operation.id}`,
      ),
    )

    await openHistory(page)

    await expectOperationRows(
      page,
      userB.operations,
    )

    await expectStatistics(
      page,
      2,
      1,
      1,
    )

    for (const operation of userA.operations) {
      await expect(
        page.getByText(`#${operation.id}`, {
          exact: true,
        }),
      ).toHaveCount(0)
    }
  })

  test('maintains isolated sessions in separate browser contexts', async ({
    page,
    browser,
    baseURL,
    request,
  }) => {
    const userA = await startWorkspace(
      page,
      request,
      2,
      1,
    )

    const otherContext =
      await browser.newContext({
        baseURL,
      })

    try {
      const otherPage =
        await otherContext.newPage()

      const userB = await startWorkspace(
        otherPage,
        request,
        1,
        1,
      )

      await expectStatistics(
        page,
        3,
        2,
        1,
      )

      await expectStatistics(
        otherPage,
        2,
        1,
        1,
      )

      await openCryptoPage(
        otherPage,
        'encrypt',
      )

      await encryptThroughUI(
        otherPage,
        {
          key: TEST_KEY,
          data: 'User B isolated operation',
          aad: 'user-b-aad',
        },
      )

      expect(
        await getStatistics(
          request,
          userB.accessToken,
        ),
      ).toEqual({
        totalOperations: 3,
        encryptionCount: 2,
        decryptionCount: 1,
      })

      expect(
        await getStatistics(
          request,
          userA.accessToken,
        ),
      ).toEqual({
        totalOperations: 3,
        encryptionCount: 2,
        decryptionCount: 1,
      })

      const historyA = await getHistory(
        request,
        userA.accessToken,
      )

      const historyB = await getHistory(
        request,
        userB.accessToken,
      )

      expect(historyA.operations)
        .toEqual(userA.operations)

      expect(historyB.totalElements).toBe(3)

      expectDisjointOperations(
        historyA.operations,
        historyB.operations,
      )

      await page.getByRole('button', {
        name: 'Log out',
      }).click()

      await expect(page).toHaveURL(
        /\/login$/,
      )

      // Logging out User A must not clear
      // User B's independent browser session.
      await expect(otherPage).toHaveURL(
        /\/encrypt$/,
      )

      await expect(
        otherPage.getByText(
          userB.credentials.username,
          {
            exact: true,
          },
        ),
      ).toBeVisible()

      await expect(
        otherPage.getByRole('button', {
          name: 'Log out',
        }),
      ).toBeVisible()

      await otherPage.getByRole(
        'navigation',
        {
          name: 'Workspace navigation',
        },
      ).getByRole('link', {
        name: 'Dashboard',
        exact: true,
      }).click()

      await expect(otherPage).toHaveURL(
        /\/dashboard$/,
      )

      await expectStatistics(
        otherPage,
        3,
        2,
        1,
      )
    } finally {
      await otherContext.close()
    }
  })
})

test.describe('Cryptographic Operation Ownership', () => {
  test('records encryption and decryption under their respective authenticated users', async ({
    page,
    request,
  }) => {
    const userA = await startWorkspace(
      page,
      request,
    )

    const userB = await createApiUser(
      request,
    )

    const plaintext =
      'CryptoFlow cross-user ownership test'

    const aad =
      'shared-authenticated-data'

    await openCryptoPage(
      page,
      'encrypt',
    )

    const payload = await encryptThroughUI(
      page,
      {
        key: TEST_KEY,
        data: plaintext,
        aad,
      },
    )

    // User B can decrypt externally supplied
    // data when given the correct key and AAD.
    const response = await request.post(
      '/api/v1/crypto/decrypt',
      {
        headers: {
          Authorization:
            `Bearer ${userB.accessToken}`,
        },

        data: {
          keyBase64: TEST_KEY,
          payloadBase64: payload,

          aadBase64: Buffer.from(
            aad,
            'utf8',
          ).toString('base64'),
        },
      },
    )

    expect(response.status()).toBe(200)

    const result: {
      plaintextBase64: string
    } = await response.json()

    expect(
      Buffer.from(
        result.plaintextBase64,
        'base64',
      ).toString('utf8'),
    ).toBe(plaintext)

    expect(
      await getStatistics(
        request,
        userA.accessToken,
      ),
    ).toEqual({
      totalOperations: 1,
      encryptionCount: 1,
      decryptionCount: 0,
    })

    expect(
      await getStatistics(
        request,
        userB.accessToken,
      ),
    ).toEqual({
      totalOperations: 1,
      encryptionCount: 0,
      decryptionCount: 1,
    })

    const historyA = await getHistory(
      request,
      userA.accessToken,
    )

    const historyB = await getHistory(
      request,
      userB.accessToken,
    )

    expect(historyA.operations)
      .toHaveLength(1)

    expect(historyB.operations)
      .toHaveLength(1)

    expect(
      historyA.operations[0].operationType,
    ).toBe('ENCRYPT')

    expect(
      historyB.operations[0].operationType,
    ).toBe('DECRYPT')

    expectDisjointOperations(
      historyA.operations,
      historyB.operations,
    )
  })
})