import { test, expect } from '@playwright/test'

test.describe('CryptoFlow E2E smoke tests', () => {
  test('backend status is available through the E2E proxy', async ({
    request,
  }) => {
    const response = await request.get(
      '/api/v1/status',
    )

    expect(response.status()).toBe(200)

    expect(await response.json()).toMatchObject({
      application: 'CryptoFlow',
      status: 'UP',
    })
  })

  test('homepage renders and connects to the real backend', async ({
    page,
  }) => {
    await page.goto('/')

    await expect(
      page.getByRole('heading', {
        name: 'CryptoFlow',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText('Backend connected', {
        exact: true,
      }),
    ).toBeVisible()
  })
})