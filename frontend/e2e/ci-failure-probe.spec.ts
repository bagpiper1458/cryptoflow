import {
  expect,
  test,
} from '@playwright/test'

test('intentional CI failure probe', async ({
  page,
}) => {
  await page.goto('/')

  await expect(
    page.getByRole('heading', {
      name: 'CryptoFlow',
      exact: true,
    }),
  ).toBeVisible()

  expect(
    1,
    'Intentional failure to verify CI failure handling',
  ).toBe(2)
})