import {
  expect,
  test,
} from '@playwright/test'

import {
  createTestCredentials,
  fillLoginForm,
  fillRegistrationForm,
  loginTestUser,
  loginThroughUI,
  matchesApiResponse,
  registerTestUser,
  registerThroughUI,
} from './helpers/auth.ts'

interface ErrorResponse {
  code: string
  message: string
}

test.describe('Registration', () => {
  test('registers a new account through the UI', async ({
    page,
  }) => {
    const credentials = createTestCredentials()

    await page.goto('/register')

    await expect(
      page.getByRole('heading', {
        name: 'Create your account',
      }),
    ).toBeVisible()

    await registerThroughUI(
      page,
      credentials,
    )

    await expect(
      page.getByRole('heading', {
        name: 'Welcome back',
      }),
    ).toBeVisible()
  })

  const invalidCases = [
    {
      name: 'invalid username',
      username: 'a!',
      password: 'ValidPassword-12345',
      confirmPassword: 'ValidPassword-12345',
      message: /Username must contain/,
    },
    {
      name: 'short password',
      username: undefined,
      password: 'TooShort',
      confirmPassword: 'TooShort',
      message: /Password must contain at least 15 characters/,
    },
    {
      name: 'oversized password',
      username: undefined,
      password: 'a'.repeat(73),
      confirmPassword: 'a'.repeat(73),
      message: /Password must not exceed 72 UTF-8 bytes/,
    },
    {
      name: 'mismatched passwords',
      username: undefined,
      password: 'ValidPassword-12345',
      confirmPassword: 'DifferentPassword-12345',
      message: /Passwords do not match/,
    },
  ]

  for (const invalidCase of invalidCases) {
    test(`rejects ${invalidCase.name} before sending an API request`, async ({
      page,
    }) => {
      const credentials = createTestCredentials()

      let registrationRequests = 0

      page.on('request', (request) => {
        if (
          request.method() === 'POST' &&
          new URL(request.url()).pathname ===
            '/api/v1/auth/register'
        ) {
          registrationRequests++
        }
      })

      await page.goto('/register')

      await fillRegistrationForm(
        page,
        {
          username:
            invalidCase.username ??
            credentials.username,

          password: invalidCase.password,
        },
        invalidCase.confirmPassword,
      )

      await page.getByRole('button', {
        name: 'Create account',
        exact: true,
      }).click()

      await expect(
        page.getByRole('alert'),
      ).toContainText(invalidCase.message)

      await expect(page).toHaveURL(
        /\/register$/,
      )

      expect(registrationRequests).toBe(0)
    })
  }

  test('rejects duplicate registration through the real backend', async ({
    page,
    request,
  }) => {
    const credentials =
      await registerTestUser(request)

    await page.goto('/register')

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
      }).click(),
    ])

    expect(response.status()).toBe(409)

    const error: ErrorResponse =
      await response.json()

    expect(error.code).toBe(
      'USERNAME_ALREADY_EXISTS',
    )

    await expect(
      page.getByRole('alert'),
    ).toContainText(error.message)

    await expect(page).toHaveURL(
      /\/register$/,
    )
  })
})

test.describe('Login', () => {
  test('rejects invalid credentials through the real backend', async ({
    page,
    request,
  }) => {
    const credentials =
      await registerTestUser(request)

    await page.goto('/login')

    await fillLoginForm(page, {
      username: credentials.username,
      password: 'IncorrectPassword-12345',
    })

    const [response] = await Promise.all([
      page.waitForResponse((response) =>
        matchesApiResponse(
          response,
          'POST',
          '/api/v1/auth/login',
        ),
      ),

      page.getByRole('button', {
        name: 'Log in',
        exact: true,
      }).click(),
    ])

    expect(response.status()).toBe(401)

    const error: ErrorResponse =
      await response.json()

    expect(error.code).toBe(
      'INVALID_CREDENTIALS',
    )

    await expect(
      page.getByRole('alert'),
    ).toContainText(error.message)

    await expect(page).toHaveURL(
      /\/login$/,
    )

    await expect(
      page.getByRole('button', {
        name: 'Log out',
      }),
    ).toHaveCount(0)
  })

  test('logs in and retrieves the authenticated user profile', async ({
    page,
    request,
  }) => {
    const credentials =
      await registerTestUser(request)

    await page.goto('/login')

    await loginThroughUI(
      page,
      credentials,
    )

    await expect(
      page.getByText('Authenticated user', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'Log out',
      }),
    ).toBeVisible()
  })
})

test.describe('Session Lifecycle', () => {
  test('preserves authentication across workspace navigation', async ({
    page,
    request,
  }) => {
    const credentials =
      await loginTestUser(page, request)

    const navigation = page.getByRole(
      'navigation',
      {
        name: 'Workspace navigation',
      },
    )

    const routes = [
      {
        label: 'Encrypt',
        pathname: '/encrypt',
      },
      {
        label: 'Decrypt',
        pathname: '/decrypt',
      },
      {
        label: 'History',
        pathname: '/history',
      },
      {
        label: 'Dashboard',
        pathname: '/dashboard',
      },
    ]

    for (const route of routes) {
      await navigation.getByRole('link', {
        name: route.label,
        exact: true,
      }).click()

      await expect(page).toHaveURL(
        new RegExp(`${route.pathname}$`),
      )

      await expect(
        page.getByRole('button', {
          name: 'Log out',
        }),
      ).toBeVisible()

      await expect(
        page.getByText(credentials.username, {
          exact: true,
        }),
      ).toBeVisible()
    }
  })

  test('redirects an authenticated user away from the login route', async ({
    page,
  }) => {
    const credentials = createTestCredentials()

    await page.goto('/login')

    await page.locator('form').getByRole(
      'link',
      {
        name: 'Register',
        exact: true,
      },
    ).click()

    await expect(page).toHaveURL(
      /\/register$/,
    )

    await registerThroughUI(
      page,
      credentials,
    )

    await loginThroughUI(
      page,
      credentials,
    )

    // Return to the previous login history entry
    // without destroying the in-memory session.
    await page.goBack()

    await expect(page).toHaveURL(
      /\/dashboard$/,
    )

    await expect(
      page.getByRole('button', {
        name: 'Log out',
      }),
    ).toBeVisible()
  })

  test('redirects an authenticated user away from the registration route', async ({
    page,
    request,
  }) => {
    const credentials =
      await registerTestUser(request)

    await page.goto('/register')

    await page.locator('form').getByRole(
      'link',
      {
        name: 'Log in',
        exact: true,
      },
    ).click()

    await expect(page).toHaveURL(
      /\/login$/,
    )

    await loginThroughUI(
      page,
      credentials,
    )

    // Return to the registration history entry.
    await page.goBack()

    await expect(page).toHaveURL(
      /\/dashboard$/,
    )

    await expect(
      page.getByRole('button', {
        name: 'Log out',
      }),
    ).toBeVisible()
  })

  test('logs out and prevents subsequent protected access', async ({
    page,
    request,
  }) => {
    await loginTestUser(page, request)

    await page.getByRole('button', {
      name: 'Log out',
    }).click()

    await expect(page).toHaveURL(
      /\/login$/,
    )

    await expect(
      page.getByRole('heading', {
        name: 'Welcome back',
      }),
    ).toBeVisible()

    await page.goto('/dashboard')

    await expect(page).toHaveURL(
      /\/login$/,
    )

    await expect(
      page.getByRole('navigation', {
        name: 'Workspace navigation',
      }),
    ).toHaveCount(0)
  })

  test('clears the in-memory session after page reload', async ({
    page,
    request,
  }) => {
    await loginTestUser(page, request)

    await page.reload()

    await expect(page).toHaveURL(
      /\/login$/,
    )

    await expect(
      page.getByRole('heading', {
        name: 'Welcome back',
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'Log out',
      }),
    ).toHaveCount(0)
  })

  test('does not persist authentication credentials in browser storage', async ({
    page,
    request,
  }) => {
    await loginTestUser(page, request)

    const storageBeforeLogout =
      await page.evaluate(() => ({
        localStorageEntries:
          window.localStorage.length,

        sessionStorageEntries:
          window.sessionStorage.length,
      }))

    expect(storageBeforeLogout).toEqual({
      localStorageEntries: 0,
      sessionStorageEntries: 0,
    })

    await page.getByRole('button', {
      name: 'Log out',
    }).click()

    await expect(page).toHaveURL(
      /\/login$/,
    )

    const storageAfterLogout =
      await page.evaluate(() => ({
        localStorageEntries:
          window.localStorage.length,

        sessionStorageEntries:
          window.sessionStorage.length,
      }))

    expect(storageAfterLogout).toEqual({
      localStorageEntries: 0,
      sessionStorageEntries: 0,
    })
  })
})