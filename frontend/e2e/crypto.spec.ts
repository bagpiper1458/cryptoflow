import { Buffer } from 'node:buffer'

import {
  expect,
  test,
  type APIRequestContext,
  type Page,
} from '@playwright/test'

import {
  loginThroughUI,
  registerTestUser,
} from './helpers/auth.ts'

import {
  TEST_KEY,
  INCORRECT_KEY,
  openCryptoPage,
  fillCryptoForm,
  submitCryptoForm,
  encryptThroughUI,
  decryptThroughUI,
  tamperPayload,
  getStatistics,
  type CryptoMode,
  type CryptoInput,
} from './helpers/crypto.ts'

async function startSession(
  page: Page,
  request: APIRequestContext,
): Promise<string> {
  const credentials =
    await registerTestUser(request)

  await page.goto('/login')

  const session = await loginThroughUI(
    page,
    credentials,
  )

  return session.accessToken
}

test.describe('Key Generation', () => {
  test('generates distinct 128-bit AES keys and controls key visibility', async ({
    page,
    request,
  }) => {
    await startSession(page, request)

    await openCryptoPage(page, 'encrypt')

    const key = page.getByLabel(
      'Encryption Key',
      {
        exact: true,
      },
    )

    const generate = page.getByRole('button', {
      name: 'Generate Key',
      exact: true,
    })

    await generate.click()

    const firstKey = await key.inputValue()

    expect(
      Buffer.from(firstKey, 'base64').length,
    ).toBe(16)

    expect(
      Buffer.from(firstKey, 'base64')
        .toString('base64'),
    ).toBe(firstKey)

    await expect(key).toHaveAttribute(
      'type',
      'password',
    )

    await page.getByRole('button', {
      name: 'Show key',
      exact: true,
    }).click()

    await expect(key).toHaveAttribute(
      'type',
      'text',
    )

    await page.getByRole('button', {
      name: 'Hide key',
      exact: true,
    }).click()

    await expect(key).toHaveAttribute(
      'type',
      'password',
    )

    await generate.click()

    const secondKey = await key.inputValue()

    expect(
      Buffer.from(secondKey, 'base64').length,
    ).toBe(16)

    expect(secondKey).not.toBe(firstKey)
  })
})

test.describe('Encryption and Decryption Round Trip', () => {
  const roundTripCases = [
    {
      name: 'ASCII plaintext with empty AAD',
      plaintext: 'Hello, CryptoFlow!',
      aad: '',
    },
    {
      name: 'Unicode plaintext with Unicode AAD',
      plaintext:
        'CryptoFlow 加密測試：こんにちは 🔐',
      aad: '驗證資料：請勿修改 🔑',
    },
  ]

  for (const roundTrip of roundTripCases) {
    test(`round trips ${roundTrip.name}`, async ({
      page,
      request,
    }) => {
      const accessToken =
        await startSession(page, request)

      expect(
        await getStatistics(
          request,
          accessToken,
        ),
      ).toEqual({
        totalOperations: 0,
        encryptionCount: 0,
        decryptionCount: 0,
      })

      await openCryptoPage(page, 'encrypt')

      const payload = await encryptThroughUI(
        page,
        {
          key: TEST_KEY,
          data: roundTrip.plaintext,
          aad: roundTrip.aad,
        },
      )

      await openCryptoPage(page, 'decrypt')

      const plaintext = await decryptThroughUI(
        page,
        {
          key: TEST_KEY,
          data: payload,
          aad: roundTrip.aad,
        },
      )

      expect(plaintext).toBe(
        roundTrip.plaintext,
      )

      expect(
        await getStatistics(
          request,
          accessToken,
        ),
      ).toEqual({
        totalOperations: 2,
        encryptionCount: 1,
        decryptionCount: 1,
      })
    })
  }

  test('uses different nonces when encrypting identical inputs', async ({
    page,
    request,
  }) => {
    const accessToken =
      await startSession(page, request)

    await openCryptoPage(page, 'encrypt')

    const input: CryptoInput = {
      key: TEST_KEY,
      data: 'Repeated encryption E2E test',
      aad: 'same-aad',
    }

    const firstPayload =
      await encryptThroughUI(page, input)

    const secondPayload =
      await encryptThroughUI(page, input)

    expect(secondPayload).not.toBe(
      firstPayload,
    )

    const firstNonce = Buffer.from(
      firstPayload,
      'base64',
    ).subarray(0, 12)

    const secondNonce = Buffer.from(
      secondPayload,
      'base64',
    ).subarray(0, 12)

    expect(secondNonce.equals(firstNonce))
      .toBe(false)

    expect(
      await getStatistics(
        request,
        accessToken,
      ),
    ).toEqual({
      totalOperations: 2,
      encryptionCount: 2,
      decryptionCount: 0,
    })
  })
})

test.describe('Input Validation', () => {
  const invalidCases: {
    name: string
    mode: CryptoMode
    input: CryptoInput
    message: string
  }[] = [
    {
      name: 'malformed Base64 key',
      mode: 'encrypt',
      input: {
        key: '%%%',
        data: 'Hello',
        aad: '',
      },
      message:
        'The encryption key must be valid Base64.',
    },
    {
      name: 'incorrect key length',
      mode: 'encrypt',
      input: {
        key: Buffer.alloc(15).toString('base64'),
        data: 'Hello',
        aad: '',
      },
      message:
        'The encryption key must contain exactly 16 bytes.',
    },
    {
      name: 'empty plaintext',
      mode: 'encrypt',
      input: {
        key: TEST_KEY,
        data: '',
        aad: '',
      },
      message: 'Plaintext is required.',
    },
    {
      name: 'oversized plaintext',
      mode: 'encrypt',
      input: {
        key: TEST_KEY,
        data: 'a'.repeat(65_537),
        aad: '',
      },
      message:
        'Plaintext must not exceed 65,536 UTF-8 bytes.',
    },
    {
      name: 'oversized AAD',
      mode: 'encrypt',
      input: {
        key: TEST_KEY,
        data: 'Hello',
        aad: 'a'.repeat(4_097),
      },
      message:
        'AAD must not exceed 4,096 UTF-8 bytes.',
    },
    {
      name: 'malformed encrypted payload',
      mode: 'decrypt',
      input: {
        key: TEST_KEY,
        data: '%%%',
        aad: '',
      },
      message:
        'The encrypted payload must be valid Base64.',
    },
    {
      name: 'undersized encrypted payload',
      mode: 'decrypt',
      input: {
        key: TEST_KEY,
        data: Buffer.alloc(27).toString('base64'),
        aad: '',
      },
      message:
        'The encrypted payload must contain at least 28 bytes.',
    },
  ]

  for (const invalidCase of invalidCases) {
    test(`rejects ${invalidCase.name} without calling the backend`, async ({
      page,
      request,
    }) => {
      const accessToken =
        await startSession(page, request)

      await openCryptoPage(
        page,
        invalidCase.mode,
      )

      let operationRequests = 0

      page.on('request', (request) => {
        if (
          request.method() === 'POST' &&
          new URL(request.url()).pathname ===
            `/api/v1/crypto/${invalidCase.mode}`
        ) {
          operationRequests++
        }
      })

      await fillCryptoForm(
        page,
        invalidCase.mode,
        invalidCase.input,
      )

      await page.getByRole('button', {
        name: invalidCase.mode === 'encrypt'
          ? 'Encrypt Data'
          : 'Decrypt Data',
        exact: true,
      }).click()

      await expect(
        page.getByRole('alert'),
      ).toContainText(invalidCase.message)

      await expect(
        page.locator('#crypto-result'),
      ).toHaveCount(0)

      expect(operationRequests).toBe(0)

      expect(
        await getStatistics(
          request,
          accessToken,
        ),
      ).toEqual({
        totalOperations: 0,
        encryptionCount: 0,
        decryptionCount: 0,
      })
    })
  }
})

test.describe('Cryptographic Failure Handling', () => {
  const failureCases = [
    'incorrect key',
    'incorrect AAD',
    'tampered payload',
  ] as const

  for (const failureCase of failureCases) {
    test(`rejects decryption with ${failureCase}`, async ({
      page,
      request,
    }) => {
      const accessToken =
        await startSession(page, request)

      await openCryptoPage(page, 'encrypt')

      const aad = 'original-aad'

      const payload = await encryptThroughUI(
        page,
        {
          key: TEST_KEY,
          data: 'Authenticated encryption test',
          aad,
        },
      )

      await openCryptoPage(page, 'decrypt')

      const input: CryptoInput = {
        key: failureCase === 'incorrect key'
          ? INCORRECT_KEY
          : TEST_KEY,

        data: failureCase === 'tampered payload'
          ? tamperPayload(payload)
          : payload,

        aad: failureCase === 'incorrect AAD'
          ? 'incorrect-aad'
          : aad,
      }

      await fillCryptoForm(
        page,
        'decrypt',
        input,
      )

      const response = await submitCryptoForm(
        page,
        'decrypt',
      )

      expect(response.status()).toBe(400)

      const error: {
        code: string
        message: string
        plaintextBase64?: string
      } = await response.json()

      expect(error.code).toBe(
        'DECRYPTION_FAILED',
      )

      expect(error.plaintextBase64)
        .toBeUndefined()

      await expect(
        page.getByRole('alert'),
      ).toContainText(error.message)

      await expect(
        page.locator('#crypto-result'),
      ).toHaveCount(0)

      // Failed decryption must not be recorded
      // as a successful operation.
      expect(
        await getStatistics(
          request,
          accessToken,
        ),
      ).toEqual({
        totalOperations: 1,
        encryptionCount: 1,
        decryptionCount: 0,
      })

      // The user remains authenticated.
      await expect(
        page.getByRole('button', {
          name: 'Log out',
        }),
      ).toBeVisible()
    })
  }
})

test.describe('Cryptographic Form State', () => {
  test('clears inputs and results when Clear is selected', async ({
    page,
    request,
  }) => {
    await startSession(page, request)

    await openCryptoPage(page, 'encrypt')

    await encryptThroughUI(
      page,
      {
        key: TEST_KEY,
        data: 'Clear form E2E test',
        aad: 'test-aad',
      },
    )

    await page.getByRole('button', {
      name: 'Show key',
      exact: true,
    }).click()

    await page.getByRole('button', {
      name: 'Clear',
      exact: true,
    }).click()

    const key = page.getByLabel(
      'Encryption Key',
      {
        exact: true,
      },
    )

    await expect(key).toHaveValue('')

    await expect(key).toHaveAttribute(
      'type',
      'password',
    )

    await expect(
      page.locator('#crypto-data'),
    ).toHaveValue('')

    await expect(
      page.locator('#crypto-aad'),
    ).toHaveValue('')

    await expect(
      page.locator('#crypto-result'),
    ).toHaveCount(0)

    await expect(
      page.getByRole('alert'),
    ).toHaveCount(0)
  })

  test('does not preserve cryptographic inputs and results across navigation', async ({
    page,
    request,
  }) => {
    await startSession(page, request)

    await openCryptoPage(page, 'encrypt')

    await encryptThroughUI(
      page,
      {
        key: TEST_KEY,
        data: 'Navigation state E2E test',
        aad: 'private-aad',
      },
    )

    await openCryptoPage(page, 'decrypt')

    await expect(
      page.locator('#crypto-key'),
    ).toHaveValue('')

    await expect(
      page.locator('#crypto-data'),
    ).toHaveValue('')

    await expect(
      page.locator('#crypto-aad'),
    ).toHaveValue('')

    await expect(
      page.locator('#crypto-result'),
    ).toHaveCount(0)

    await openCryptoPage(page, 'encrypt')

    await expect(
      page.locator('#crypto-key'),
    ).toHaveValue('')

    await expect(
      page.locator('#crypto-data'),
    ).toHaveValue('')

    await expect(
      page.locator('#crypto-aad'),
    ).toHaveValue('')

    await expect(
      page.locator('#crypto-result'),
    ).toHaveCount(0)
  })
})