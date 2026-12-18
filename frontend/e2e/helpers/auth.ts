import { randomUUID } from 'node:crypto'

import {
  expect,
  type APIRequestContext,
  type Page,
  type Response,
} from '@playwright/test'

export interface TestCredentials {
  username: string
  password: string
}

interface LoginResponse {
  accessToken: string
  tokenType: string
  expiresIn: number
}

interface UserProfileResponse {
  id: number
  username: string
  createdAt: string
}

export function createTestCredentials(): TestCredentials {
  return {
    username: `e2e_${randomUUID().replaceAll('-', '')}`,
    password: `CryptoFlow-E2E-${randomUUID()}`,
  }
}

export function matchesApiResponse(
  response: Response,
  method: string,
  pathname: string,
): boolean {
  return (
    response.request().method() === method &&
    new URL(response.url()).pathname === pathname
  )
}

export async function registerTestUser(
  request: APIRequestContext,
  credentials = createTestCredentials(),
): Promise<TestCredentials> {
  const response = await request.post(
    '/api/v1/auth/register',
    {
      data: credentials,
    },
  )

  expect(response.status()).toBe(201)

  return credentials
}

export async function fillRegistrationForm(
  page: Page,
  credentials: TestCredentials,
  confirmPassword = credentials.password,
): Promise<void> {
  await expect(
    page.getByRole('heading', {
      name: 'Create your account',
      exact: true,
    }),
  ).toBeVisible()

  await page.getByLabel('Username', {
    exact: true,
  }).fill(credentials.username)

  await page.getByLabel('Password', {
    exact: true,
  }).fill(credentials.password)

  await page.getByLabel('Confirm password', {
    exact: true,
  }).fill(confirmPassword)
}

export async function fillLoginForm(
  page: Page,
  credentials: TestCredentials,
): Promise<void> {
  await expect(
    page.getByRole('heading', {
      name: 'Welcome back',
      exact: true,
    }),
  ).toBeVisible()

  await page.getByLabel('Username', {
    exact: true,
  }).fill(credentials.username)

  await page.getByLabel('Password', {
    exact: true,
  }).fill(credentials.password)
}

export async function registerThroughUI(
  page: Page,
  credentials: TestCredentials,
): Promise<void> {
  await fillRegistrationForm(
    page,
    credentials,
  )

  const [response] = await Promise.all([
    page.waitForResponse((response) =>
      matchesApiResponse(
        response,
        'POST',
        '/api/v1/auth/register',
      ),
    ),

    page.getByRole('button', {
      name: 'Create account',
      exact: true,
    }).click(),
  ])

  expect(response.status()).toBe(201)

  await expect(page).toHaveURL(
    /\/login\?registered=1$/,
  )

  await expect(
    page.getByRole('status'),
  ).toContainText(
    'Account created successfully.',
  )
}

export async function loginThroughUI(
  page: Page,
  credentials: TestCredentials,
): Promise<LoginResponse> {
  await fillLoginForm(page, credentials)

  const [
    loginResponse,
    profileResponse,
  ] = await Promise.all([
    page.waitForResponse((response) =>
      matchesApiResponse(
        response,
        'POST',
        '/api/v1/auth/login',
      ),
    ),

    page.waitForResponse((response) =>
      matchesApiResponse(
        response,
        'GET',
        '/api/v1/users/me',
      ),
    ),

    page.getByRole('button', {
      name: 'Log in',
      exact: true,
    }).click(),
  ])

  expect(loginResponse.status()).toBe(200)
  expect(profileResponse.status()).toBe(200)

  const session: LoginResponse =
    await loginResponse.json()

  const profile: UserProfileResponse =
    await profileResponse.json()

  expect(
    typeof session.accessToken === 'string' &&
      session.accessToken.length > 0,
  ).toBe(true)

  expect(session.tokenType).toBe('Bearer')
  expect(session.expiresIn).toBeGreaterThan(0)

  expect(profile.id).toBeGreaterThan(0)
  expect(profile.username).toBe(credentials.username)

  const headers =
    await profileResponse.request().allHeaders()

  expect(
    headers.authorization ===
      `Bearer ${session.accessToken}`,
  ).toBe(true)

  await expect(page).toHaveURL(
    /\/dashboard$/,
  )

  await expect(
    page.getByRole('heading', {
      name: 'Dashboard',
      exact: true,
    }),
  ).toBeVisible()

  await expect(
    page.getByText(credentials.username, {
      exact: true,
    }),
  ).toBeVisible()

  return session
}

export async function loginTestUser(
  page: Page,
  request: APIRequestContext,
): Promise<TestCredentials> {
  const credentials =
    await registerTestUser(request)

  await page.goto('/login')

  await loginThroughUI(
    page,
    credentials,
  )

  return credentials
}