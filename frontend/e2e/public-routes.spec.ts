import { test, expect } from '@playwright/test'
import { jobsPath, sampleJob, unknownJobId } from './helpers/jobs.ts'

test.describe('Public navigation', () => {
  test('renders the homepage and unauthenticated navigation', async ({
    page,
  }) => {
    await page.goto('/')

    await expect(
      page.getByRole('heading', {
        name: 'CryptoFlow',
        exact: true,
      }),
    ).toBeVisible()

    const header = page.getByRole('banner')

    await expect(page.getByRole('link', { name: 'Jobs', exact: true })).toHaveCount(0)
    await expect(page.getByRole('navigation', { name: 'Workspace navigation' })).toHaveCount(0)

    const navigation = header.getByRole('navigation', {
      name: 'Public navigation',
    })

    await expect(
      navigation.getByRole('link', {
        name: 'Home',
        exact: true,
      }),
    ).toHaveAttribute('aria-current', 'page')

    await expect(
      navigation.getByRole('link', {
        name: 'Benchmarks',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      header.getByRole('link', {
        name: 'Log in',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      header.getByRole('link', {
        name: 'Register',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      navigation.getByRole('link', {
        name: 'Dashboard',
        exact: true,
      }),
    ).toHaveCount(0)

    await expect(
      header.getByRole('button', {
        name: 'Log out',
        exact: true,
      }),
    ).toHaveCount(0)

    await expect(
      page.getByRole('heading', {
        name: 'Authenticated Encryption',
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('heading', {
        name: 'Operation History',
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('heading', {
        name: 'Performance Analysis',
      }),
    ).toBeVisible()
  })

  test('navigates between home and benchmarks', async ({
    page,
  }) => {
    await page.goto('/')

    const navigation = page.getByRole('navigation', {
      name: 'Public navigation',
    })

    await navigation.getByRole('link', {
      name: 'Benchmarks',
      exact: true,
    }).click()

    await expect(page).toHaveURL(/\/benchmarks$/)

    await expect(
      page.getByRole('heading', {
        name: 'Performance Benchmarks',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      navigation.getByRole('link', {
        name: 'Benchmarks',
        exact: true,
      }),
    ).toHaveAttribute('aria-current', 'page')

    await navigation.getByRole('link', {
      name: 'Home',
      exact: true,
    }).click()

    await expect(page).toHaveURL('/')

    await expect(
      page.getByRole('heading', {
        name: 'CryptoFlow',
        exact: true,
      }),
    ).toBeVisible()
  })

  test('opens the login page from public navigation', async ({
    page,
  }) => {
    await page.goto('/')

    await page.getByRole('banner')
      .getByRole('link', {
        name: 'Log in',
        exact: true,
      })
      .click()

    await expect(page).toHaveURL(/\/login$/)

    await expect(
      page.getByRole('heading', {
        name: 'Welcome back',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByLabel('Username', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByLabel('Password', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'Log in',
        exact: true,
      }),
    ).toBeEnabled()
  })

  test('opens the registration page from public navigation', async ({
    page,
  }) => {
    await page.goto('/')

    await page.getByRole('banner')
      .getByRole('link', {
        name: 'Register',
        exact: true,
      })
      .click()

    await expect(page).toHaveURL(/\/register$/)

    await expect(
      page.getByRole('heading', {
        name: 'Create your account',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByLabel('Username', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByLabel('Password', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByLabel('Confirm password', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'Create account',
        exact: true,
      }),
    ).toBeEnabled()
  })

  test('routes the Get Started action to registration', async ({
    page,
  }) => {
    await page.goto('/')

    await page.getByRole('link', {
      name: 'Get Started',
      exact: true,
    }).click()

    await expect(page).toHaveURL(/\/register$/)

    await expect(
      page.getByRole('heading', {
        name: 'Create your account',
        exact: true,
      }),
    ).toBeVisible()
  })
})

test.describe('Public benchmark dashboard', () => {
  test('renders archived benchmark data without requesting backend APIs', async ({
    page,
  }) => {
    const apiRequests: string[] = []

    page.on('request', (request) => {
      const url = new URL(request.url())

      if (url.pathname.startsWith('/api/')) {
        apiRequests.push(url.pathname)
      }
    })

    await page.goto('/benchmarks')

    await expect(
      page.getByRole('heading', {
        name: 'Performance Benchmarks',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('heading', {
        name: 'Research Overview',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText('Benchmark configurations', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText(
        '360 primary measurement observations',
        { exact: true },
      ),
    ).toBeVisible()

    await expect(
      page.getByRole('heading', {
        name: 'Benchmark Methodology',
        exact: true,
      }),
    ).toBeVisible()

    expect(apiRequests).toEqual([])
  })
})

test.describe('Live backend connectivity', () => {
  test('refreshes backend status through a real HTTP request', async ({
    page,
  }) => {
    await page.goto('/')

    await expect(
      page.getByText('Backend connected', {
        exact: true,
      }),
    ).toBeVisible()

    const refreshButton = page.getByRole('button', {
      name: 'Refresh backend status',
      exact: true,
    })

    await expect(refreshButton).toBeEnabled()

    const responsePromise = page.waitForResponse(
      (response) =>
        new URL(response.url()).pathname ===
          '/api/v1/status' &&
        response.request().method() === 'GET',
    )

    await refreshButton.click()

    const response = await responsePromise

    expect(response.status()).toBe(200)

    expect(await response.json()).toMatchObject({
      application: 'CryptoFlow',
      status: 'UP',
    })

    await expect(
      page.getByText('Backend connected', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(refreshButton).toBeEnabled()
  })
})

test.describe('Unknown route handling', () => {
  test('displays the not-found page and returns home', async ({
    page,
  }) => {
    await page.goto('/nonexistent-e2e-page')

    await expect(
      page.getByRole('heading', {
        name: 'Page Not Found',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText(
        'The requested page does not exist.',
        { exact: true },
      ),
    ).toBeVisible()

    await page.getByRole('link', {
      name: 'Back to Home',
      exact: true,
    }).click()

    await expect(page).toHaveURL('/')

    await expect(
      page.getByRole('heading', {
        name: 'CryptoFlow',
        exact: true,
      }),
    ).toBeVisible()
  })
})

test.describe('Protected routes without authentication', () => {
  const protectedRoutes = [
    '/dashboard',
    '/encrypt',
    '/decrypt',
    '/history',
    '/jobs',
  ]

  for (const route of protectedRoutes) {
    test(`redirects unauthenticated access to ${route}`, async ({
      page,
    }) => {
      await page.goto(route)

      await expect(page).toHaveURL(/\/login$/)

      await expect(
        page.getByRole('heading', {
          name: 'Welcome back',
          exact: true,
        }),
      ).toBeVisible()

      await expect(
        page.getByRole('button', {
          name: 'Log in',
          exact: true,
        }),
      ).toBeVisible()
    })
  }
})

test.describe('Backend authorization without authentication', () => {
  const protectedGetEndpoints = [
    '/api/v1/users/me',
    '/api/v1/crypto/operations?page=0&size=5',
    '/api/v1/crypto/statistics',
    jobsPath,
    `${jobsPath}/${unknownJobId}`,
  ]

  for (const endpoint of protectedGetEndpoints) {
    test(`rejects unauthenticated GET ${endpoint}`, async ({
      request,
    }) => {
      const response = await request.get(endpoint)

      expect(response.status()).toBe(401)
      if (endpoint.startsWith(jobsPath)) {
        expect((await response.json()).code).toBe('UNAUTHORIZED')
      }
    })
  }

  test('rejects unauthenticated matrix submission', async ({ request }) => {
    const response = await request.post(`${jobsPath}/matrix`, { data: sampleJob })
    expect(response.status()).toBe(401)
    expect((await response.json()).code).toBe('UNAUTHORIZED')
  })

  test('rejects unauthenticated job cancellation', async ({ request }) => {
    const response = await request.post(`${jobsPath}/${unknownJobId}/cancel`)
    expect(response.status()).toBe(401)
    expect((await response.json()).code).toBe('UNAUTHORIZED')
  })

  test('rejects unauthenticated encryption', async ({
    request,
  }) => {
    const response = await request.post(
      '/api/v1/crypto/encrypt',
      {
        data: {
          keyBase64: 'AAECAwQFBgcICQoLDA0ODw==',
          plaintextBase64: 'SGVsbG8=',
          aadBase64: '',
        },
      },
    )

    expect(response.status()).toBe(401)
  })

  test('rejects unauthenticated decryption', async ({
    request,
  }) => {
    const response = await request.post(
      '/api/v1/crypto/decrypt',
      {
        data: {
          keyBase64: 'AAECAwQFBgcICQoLDA0ODw==',

          // Synthetic test-only payload.
          payloadBase64: 'A'.repeat(40),

          aadBase64: '',
        },
      },
    )

    expect(response.status()).toBe(401)
  })
})
