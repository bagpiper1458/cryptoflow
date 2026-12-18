import { Buffer } from 'node:buffer'

import {
  expect,
  type APIRequestContext,
  type Page,
  type Response,
} from '@playwright/test'

import {
  matchesApiResponse,
} from './auth.ts'

export type CryptoMode = 'encrypt' | 'decrypt'

export interface CryptoInput {
  key: string
  data: string
  aad: string
}

export interface OperationStatistics {
  totalOperations: number
  encryptionCount: number
  decryptionCount: number
}

// Deterministic test-only cryptographic keys.
export const TEST_KEY =
  Buffer.alloc(16, 0x11).toString('base64')

export const INCORRECT_KEY =
  Buffer.alloc(16, 0x22).toString('base64')

export async function openCryptoPage(
  page: Page,
  mode: CryptoMode,
): Promise<void> {
  const isEncrypt = mode === 'encrypt'

  await page.getByRole('navigation', {
    name: 'Workspace navigation',
  }).getByRole('link', {
    name: isEncrypt ? 'Encrypt' : 'Decrypt',
    exact: true,
  }).click()

  await expect(page).toHaveURL(
    new RegExp(`/${mode}$`),
  )

  await expect(
    page.getByRole('heading', {
      name: isEncrypt
        ? 'Encrypt Data'
        : 'Decrypt Data',
      exact: true,
    }),
  ).toBeVisible()
}

export async function fillCryptoForm(
  page: Page,
  mode: CryptoMode,
  input: CryptoInput,
): Promise<void> {
  const form = page.locator('form')

  await expect(
    page.getByRole('heading', {
      name: mode === 'encrypt'
        ? 'Encrypt Data'
        : 'Decrypt Data',
      exact: true,
    }),
  ).toBeVisible()

  await form.getByLabel('Encryption Key', {
    exact: true,
  }).fill(input.key)

  await form.getByLabel(
    mode === 'encrypt'
      ? 'Plaintext'
      : 'Encrypted Payload (Base64)',
    {
      exact: true,
    },
  ).fill(input.data)

  await form.getByLabel(
    /^Additional Authenticated Data/,
  ).fill(input.aad)
}

export async function submitCryptoForm(
  page: Page,
  mode: CryptoMode,
): Promise<Response> {
  const [response] = await Promise.all([
    page.waitForResponse((response) =>
      matchesApiResponse(
        response,
        'POST',
        `/api/v1/crypto/${mode}`,
      ),
    ),

    page.getByRole('button', {
      name: mode === 'encrypt'
        ? 'Encrypt Data'
        : 'Decrypt Data',
      exact: true,
    }).click(),
  ])

  return response
}

export async function encryptThroughUI(
  page: Page,
  input: CryptoInput,
): Promise<string> {
  await fillCryptoForm(
    page,
    'encrypt',
    input,
  )

  const response = await submitCryptoForm(
    page,
    'encrypt',
  )

  expect(response.status()).toBe(200)

  const body: {
    payloadBase64: string
  } = await response.json()

  await expect(
    page.getByRole('heading', {
      name: 'Encryption Result',
    }),
  ).toBeVisible()

  await expect(
    page.locator('#crypto-result'),
  ).toHaveValue(body.payloadBase64)

  await expect(
    page.getByRole('status').filter({
      hasText: 'Success',
    }),
  ).toBeVisible()

  const payload = Buffer.from(
    body.payloadBase64,
    'base64',
  )

  expect(
    payload.toString('base64'),
  ).toBe(body.payloadBase64)

  // 12-byte nonce + ciphertext + 16-byte tag.
  expect(payload.length).toBe(
    Buffer.byteLength(input.data, 'utf8') + 28,
  )

  return body.payloadBase64
}

export async function decryptThroughUI(
  page: Page,
  input: CryptoInput,
): Promise<string> {
  await fillCryptoForm(
    page,
    'decrypt',
    input,
  )

  const response = await submitCryptoForm(
    page,
    'decrypt',
  )

  expect(response.status()).toBe(200)

  const body: {
    plaintextBase64: string
  } = await response.json()

  const plaintext = Buffer.from(
    body.plaintextBase64,
    'base64',
  ).toString('utf8')

  await expect(
    page.getByRole('heading', {
      name: 'Decryption Result',
    }),
  ).toBeVisible()

  await expect(
    page.locator('#crypto-result'),
  ).toHaveValue(plaintext)

  await expect(
    page.getByRole('status').filter({
      hasText: 'Success',
    }),
  ).toBeVisible()

  return plaintext
}

export function tamperPayload(
  payloadBase64: string,
): string {
  const bytes = Buffer.from(
    payloadBase64,
    'base64',
  )

  bytes[bytes.length - 1] ^= 0x01

  return bytes.toString('base64')
}

export async function getStatistics(
  request: APIRequestContext,
  accessToken: string,
): Promise<OperationStatistics> {
  const response = await request.get(
    '/api/v1/crypto/statistics',
    {
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
    },
  )

  expect(response.status()).toBe(200)

  return await response.json()
}