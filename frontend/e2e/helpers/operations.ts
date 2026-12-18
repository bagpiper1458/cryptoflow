import { Buffer } from 'node:buffer'

import {
  expect,
  type APIRequestContext,
  type Page,
} from '@playwright/test'

import {
  registerTestUser,
  loginThroughUI,
  matchesApiResponse,
} from './auth.ts'

import {
  TEST_KEY,
} from './crypto.ts'

export interface Operation {
  id: number
  operationType: 'ENCRYPT' | 'DECRYPT'
  createdAt: string
}

export interface OperationHistory {
  operations: Operation[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
}

export const SEED_PLAINTEXT =
  'CryptoFlow E2E private test plaintext'

export const SEED_AAD =
  'CryptoFlow E2E private test AAD'

export async function seedOperations(
  request: APIRequestContext,
  accessToken: string,
  encryptionCount: number,
  decryptionCount: number,
): Promise<void> {
  const headers = {
    Authorization: `Bearer ${accessToken}`,
  }

  const aadBase64 = Buffer.from(
    SEED_AAD,
    'utf8',
  ).toString('base64')

  let payload = ''

  for (
    let index = 0;
    index < encryptionCount;
    index++
  ) {
    const response = await request.post(
      '/api/v1/crypto/encrypt',
      {
        headers,

        data: {
          keyBase64: TEST_KEY,

          plaintextBase64: Buffer.from(
            `${SEED_PLAINTEXT} ${index}`,
            'utf8',
          ).toString('base64'),

          aadBase64,
        },
      },
    )

    expect(response.status()).toBe(200)

    const body: {
      payloadBase64: string
    } = await response.json()

    payload = body.payloadBase64
  }

  if (decryptionCount > 0 && !payload) {
    throw new Error(
      'An encrypted payload is required to seed decryption operations.',
    )
  }

  for (
    let index = 0;
    index < decryptionCount;
    index++
  ) {
    const response = await request.post(
      '/api/v1/crypto/decrypt',
      {
        headers,

        data: {
          keyBase64: TEST_KEY,
          payloadBase64: payload,
          aadBase64,
        },
      },
    )

    expect(response.status()).toBe(200)
  }
}

export async function getHistory(
  request: APIRequestContext,
  accessToken: string,
  page = 0,
  size = 100,
): Promise<OperationHistory> {
  const response = await request.get(
    '/api/v1/crypto/operations',
    {
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },

      params: {
        page,
        size,
      },
    },
  )

  expect(response.status()).toBe(200)

  return await response.json()
}

export async function startWorkspace(
  page: Page,
  request: APIRequestContext,
  encryptionCount = 0,
  decryptionCount = 0,
) {
  const credentials =
    await registerTestUser(request)

  // Obtain a real token for test data preparation.
  const loginResponse = await request.post(
    '/api/v1/auth/login',
    {
      data: credentials,
    },
  )

  expect(loginResponse.status()).toBe(200)

  const session: {
    accessToken: string
  } = await loginResponse.json()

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

  // Sign in through the actual browser UI.
  await page.goto('/login')

  const browserSession = await loginThroughUI(
    page,
    credentials,
  )

  return {
    credentials,
    accessToken: browserSession.accessToken,
    operations: history.operations,
  }
}

export async function expectStatCard(
  page: Page,
  title: string,
  value: number,
): Promise<void> {
  const card = page.getByRole('article').filter({
    has: page.getByRole('heading', {
      name: title,
      exact: true,
    }),
  })

  await expect(
    card.getByText(
      value.toLocaleString('en-US'),
      {
        exact: true,
      },
    ),
  ).toBeVisible()
}

export async function expectStatistics(
  page: Page,
  total: number,
  encryptions: number,
  decryptions: number,
): Promise<void> {
  await expectStatCard(
    page,
    'Total Operations',
    total,
  )

  await expectStatCard(
    page,
    'Encryptions',
    encryptions,
  )

  await expectStatCard(
    page,
    'Decryptions',
    decryptions,
  )
}

export async function waitForHistoryPage(
  page: Page,
  pageIndex: number,
  size: number,
  action: () => Promise<void>,
): Promise<OperationHistory> {
  const [response] = await Promise.all([
    page.waitForResponse((response) => {
      if (
        !matchesApiResponse(
          response,
          'GET',
          '/api/v1/crypto/operations',
        )
      ) {
        return false
      }

      const url = new URL(response.url())

      return (
        url.searchParams.get('page') ===
          String(pageIndex) &&
        url.searchParams.get('size') ===
          String(size)
      )
    }),

    action(),
  ])

  expect(response.status()).toBe(200)

  const history: OperationHistory =
    await response.json()

  expect(history.page).toBe(pageIndex)
  expect(history.size).toBe(size)

  return history
}

export async function openHistory(
  page: Page,
): Promise<OperationHistory> {
  const history = await waitForHistoryPage(
    page,
    0,
    5,
    () => page.getByRole('navigation', {
      name: 'Workspace navigation',
    }).getByRole('link', {
      name: 'History',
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

  return history
}

export async function expectOperationRows(
  page: Page,
  operations: Operation[],
): Promise<void> {
  const table = page.getByRole('table', {
    name: 'Your cryptographic operation history',
  })

  await expect(
    table.locator('tbody tr'),
  ).toHaveCount(operations.length)

  await expect(
    table.locator(
      'tbody tr td:first-child',
    ),
  ).toHaveText(
    operations.map(
      (operation) => `#${operation.id}`,
    ),
  )

  await expect(
    table.locator(
      'tbody tr td:nth-child(2)',
    ),
  ).toHaveText(
    operations.map((operation) =>
      operation.operationType === 'ENCRYPT'
        ? 'Encryption'
        : 'Decryption',
    ),
  )
}