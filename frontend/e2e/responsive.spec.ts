import {
  expect,
  test,
  type Page,
} from '@playwright/test'

import {
  TEST_KEY,
  openCryptoPage,
  encryptThroughUI,
  decryptThroughUI,
} from './helpers/crypto.ts'

import {
  startWorkspace,
  expectStatistics,
  openHistory,
  waitForHistoryPage,
  expectOperationRows,
} from './helpers/operations.ts'

import {
  details, expectResult, jobRow, openJobs, readPage, sampleJob, seedPage, submitJob,
} from './helpers/jobs.ts'

const VIEWPORTS = [
  {
    name: 'Mobile',
    width: 390,
    height: 844,
  },
  {
    name: 'Tablet',
    width: 768,
    height: 1024,
  },
  {
    name: 'Desktop',
    width: 1440,
    height: 900,
  },
]

async function expectNoHorizontalOverflow(
  page: Page,
): Promise<void> {
  await expect.poll(
    async () => page.evaluate(() => {
      const viewportWidth =
        document.documentElement.clientWidth

      const contentWidth = Math.max(
        document.documentElement.scrollWidth,
        document.body.scrollWidth,
      )

      return contentWidth - viewportWidth
    }),
    {
      message:
        'The document should not overflow horizontally.',
    },
  ).toBeLessThanOrEqual(1)
}

async function expectWorkspaceNavigation(
  page: Page,
): Promise<void> {
  const navigation = page.getByRole(
    'navigation',
    {
      name: 'Workspace navigation',
    },
  )

  await expect(navigation).toBeVisible()

  for (const label of [
    'Dashboard',
    'Encrypt',
    'Decrypt',
    'History',
    'Jobs',
    'Benchmarks',
  ]) {
    await expect(
      navigation.getByRole('link', {
        name: label,
        exact: true,
      }),
    ).toBeVisible()
  }

  await expect(
    page.getByRole('button', {
      name: 'Log out',
      exact: true,
    }),
  ).toBeVisible()
}

test.describe('Responsive matrix jobs', () => {
  for (const viewport of [...VIEWPORTS, { name: 'Narrow mobile', width: 320, height: 720 }]) {
    test(`supports job management on ${viewport.name}`, async ({ page, request }, testInfo) => {
      await page.setViewportSize({ width: viewport.width, height: viewport.height })
      const { accessToken } = await startWorkspace(page, request)
      await seedPage(request, accessToken)
      await expectWorkspaceNavigation(page)
      await openJobs(page)
      await expectNoHorizontalOverflow(page)

      const form = page.getByRole('form', { name: 'New verification' })
      const type = form.getByRole('combobox', { name: 'Matrix type' })
      const dimension = form.getByRole('combobox', { name: 'Dimension' })
      const vectors = form.getByRole('spinbutton', { name: 'Vector count' })
      const fixture = form.getByRole('combobox', { name: 'Fixture' })
      const submit = form.getByRole('button', { name: 'Submit job' })
      await type.selectOption('CIRCULANT')
      await type.focus()
      await page.keyboard.press('Tab')
      await expect(dimension).toBeFocused()
      await expect(dimension).toHaveCSS('outline-style', 'solid')
      await expect(dimension).not.toHaveCSS('outline-width', '0px')
      await dimension.selectOption('64')
      await vectors.fill('2')
      await fixture.selectOption('IDENTITY')
      await fixture.focus()
      await page.keyboard.press('Tab')
      await expect(submit).toBeFocused()
      const command = { ...sampleJob, matrixType: 'CIRCULANT' } as const
      const id = await submitJob(page, command)
      await readPage(page, () => page.getByLabel('Rows per page').selectOption('5'), 0, 5)
      const next = page.getByRole('button', { name: 'Next page' })
      const previous = page.getByRole('button', { name: 'Previous page' })
      await expect(previous).toBeDisabled()
      await readPage(page, () => next.click(), 1, 5)
      await expect(next).toBeDisabled()
      await readPage(page, () => previous.click(), 0, 5)
      const row = jobRow(page, id)
      await row.press('Enter')
      await expect(details(page)).toBeFocused()
      await expectResult(page, id, command)
      await expectNoHorizontalOverflow(page)

      // Check the rendered boxes as well as the document, including clipped text.
      for (const element of [
        type, dimension, vectors, fixture, submit, next, previous,
        row, details(page), row.getByText(id), details(page).getByText(id),
      ]) {
        await expect(element).toBeVisible()
        const fits = await element.evaluate(node => {
          const bounds = node.getBoundingClientRect()
          return bounds.left >= -1 && bounds.right <= document.documentElement.clientWidth + 1
            && node.scrollWidth <= node.clientWidth + 1
        })
        expect(fits, `Horizontal fit at ${viewport.width}px for ${element}`).toBe(true)
      }
      if (viewport.name === 'Desktop' || viewport.name === 'Mobile') {
        await page.screenshot({
          path: testInfo.outputPath(`jobs-${viewport.width}.png`),
          fullPage: true,
          mask: [page.getByRole('banner').getByText('Authenticated user').locator('..')],
        })
      }
      await page.keyboard.press('Tab')
      const close = page.getByRole('button', { name: 'Close job details' })
      await expect(close).toBeFocused()
      await close.press('Enter')
      await expect(page.getByRole('region', { name: 'Your jobs' })).toBeFocused()
    })
  }
})

test.describe('Responsive Public Pages', () => {
  for (const viewport of VIEWPORTS) {
    test(`renders public routes without horizontal overflow on ${viewport.name}`, async ({
      page,
    }) => {
      await page.setViewportSize({
        width: viewport.width,
        height: viewport.height,
      })

      await page.goto('/')

      await expect(
        page.getByRole('heading', {
          name: 'CryptoFlow',
          exact: true,
        }),
      ).toBeVisible()

      await expectNoHorizontalOverflow(page)

      const navigation = page.getByRole(
        'navigation',
        {
          name: 'Public navigation',
        },
      )

      await expect(navigation).toBeVisible()

      await navigation.getByRole('link', {
        name: 'Benchmarks',
        exact: true,
      }).click()

      await expect(page).toHaveURL(
        /\/benchmarks$/,
      )

      await expect(
        page.getByRole('heading', {
          name: 'Performance Benchmarks',
          exact: true,
        }),
      ).toBeVisible()

      await expect(
        page.getByRole('heading', {
          name: 'Benchmark Methodology',
          exact: true,
        }),
      ).toBeVisible()

      await expectNoHorizontalOverflow(page)

      await page.getByRole('link', {
        name: 'Log in',
        exact: true,
      }).click()

      await expect(page).toHaveURL(
        /\/login$/,
      )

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

      await expectNoHorizontalOverflow(page)

      await page.locator('form')
        .getByRole('link', {
          name: 'Register',
          exact: true,
        }).click()

      await expect(page).toHaveURL(
        /\/register$/,
      )

      await expect(
        page.getByRole('heading', {
          name: 'Create your account',
          exact: true,
        }),
      ).toBeVisible()

      await expect(
        page.getByLabel('Confirm password', {
          exact: true,
        }),
      ).toBeVisible()

      await expectNoHorizontalOverflow(page)
    })
  }
})

test.describe('Responsive Workspace', () => {
  test('renders the mobile dashboard and workspace navigation', async ({
    page,
    request,
  }) => {
    await page.setViewportSize({
      width: 390,
      height: 844,
    })

    await startWorkspace(
      page,
      request,
      3,
      1,
    )

    await expectStatistics(
      page,
      4,
      3,
      1,
    )

    await expectWorkspaceNavigation(page)

    await expect(
      page.getByRole('heading', {
        name: 'Operation Distribution',
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('heading', {
        name: 'Recent Activity',
      }),
    ).toBeVisible()

    await expect(
      page.getByText('75.0%', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText('25.0%', {
        exact: true,
      }),
    ).toBeVisible()

    await expectNoHorizontalOverflow(page)

    // On mobile, the sidebar is positioned
    // above the main workspace.
    const sidebar =
      await page.locator('aside').boundingBox()

    const main =
      await page.getByRole('main').boundingBox()

    expect(sidebar).not.toBeNull()
    expect(main).not.toBeNull()

    if (!sidebar || !main) {
      throw new Error(
        'Workspace layout is not visible.',
      )
    }

    expect(main.y).toBeGreaterThanOrEqual(
      sidebar.y + sidebar.height - 1,
    )
  })

  test('supports encryption and decryption on a mobile viewport', async ({
    page,
    request,
  }) => {
    await page.setViewportSize({
      width: 390,
      height: 844,
    })

    await startWorkspace(page, request)

    await openCryptoPage(
      page,
      'encrypt',
    )

    await expectNoHorizontalOverflow(page)

    const plaintext =
      'CryptoFlow 手機版加解密測試 🔐 '.repeat(20)

    const aad = 'mobile-e2e-aad'

    const payload = await encryptThroughUI(
      page,
      {
        key: TEST_KEY,
        data: plaintext,
        aad,
      },
    )

    await expect(
      page.getByRole('button', {
        name: 'Copy Payload',
      }),
    ).toBeVisible()

    await expectNoHorizontalOverflow(page)

    await page.getByRole('link', {
      name: 'Go to Decryption',
    }).click()

    await expect(page).toHaveURL(
      /\/decrypt$/,
    )

    await expect(
      page.getByRole('heading', {
        name: 'Decrypt Data',
        exact: true,
      }),
    ).toBeVisible()

    const decrypted = await decryptThroughUI(
      page,
      {
        key: TEST_KEY,
        data: payload,
        aad,
      },
    )

    expect(decrypted).toBe(plaintext)

    await expect(
      page.getByRole('button', {
        name: 'Copy Result',
      }),
    ).toBeVisible()

    await expectNoHorizontalOverflow(page)
  })

  test('renders mobile history cards and supports pagination', async ({
    page,
    request,
  }) => {
    await page.setViewportSize({
      width: 390,
      height: 844,
    })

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

    const history = await openHistory(page)

    expect(history.totalPages).toBe(2)

    // Desktop table exists in the DOM,
    // but must be hidden on mobile.
    await expect(
      page.locator('main table'),
    ).toBeHidden()

    const mobileCards =
      page.locator('main ul')

    await expect(mobileCards).toBeVisible()

    await expect(
      mobileCards.locator('li'),
    ).toHaveCount(5)

    for (
      const operation of operations.slice(0, 5)
    ) {
      await expect(
        mobileCards.getByText(
          `#${operation.id}`,
          {
            exact: true,
          },
        ),
      ).toBeVisible()
    }

    await expectNoHorizontalOverflow(page)

    await waitForHistoryPage(
      page,
      1,
      5,
      () => page.getByRole('button', {
        name: 'Next page',
      }).click(),
    )

    await expect(
      mobileCards.locator('li'),
    ).toHaveCount(1)

    await expect(
      mobileCards.getByText(
        `#${operations[5].id}`,
        {
          exact: true,
        },
      ),
    ).toBeVisible()

    await expect(
      page.getByText('Page 2 of 2', {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'Next page',
      }),
    ).toBeDisabled()

    await expectNoHorizontalOverflow(page)
  })

  test('switches history and workspace layouts across viewport sizes without losing the session', async ({
    page,
    request,
  }) => {
    await page.setViewportSize({
      width: 768,
      height: 1024,
    })

    const {
      credentials,
      operations,
    } = await startWorkspace(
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

    await openHistory(page)

    await expectOperationRows(
      page,
      operations.slice(0, 5),
    )

    await expect(
      page.locator('main ul'),
    ).toBeHidden()

    await expectNoHorizontalOverflow(page)

    // Resize to desktop without reloading.
    await page.setViewportSize({
      width: 1440,
      height: 900,
    })

    await expectWorkspaceNavigation(page)

    await expectOperationRows(
      page,
      operations.slice(0, 5),
    )

    const sidebar =
      await page.locator('aside').boundingBox()

    const main =
      await page.getByRole('main').boundingBox()

    expect(sidebar).not.toBeNull()
    expect(main).not.toBeNull()

    if (!sidebar || !main) {
      throw new Error(
        'Desktop workspace layout is not visible.',
      )
    }

    // On desktop, the sidebar must appear
    // beside the main workspace.
    expect(main.x).toBeGreaterThanOrEqual(
      sidebar.x + sidebar.width - 1,
    )

    await expectNoHorizontalOverflow(page)

    // Resize to mobile.
    await page.setViewportSize({
      width: 390,
      height: 844,
    })

    await expect(
      page.locator('main table'),
    ).toBeHidden()

    await expect(
      page.locator('main ul'),
    ).toBeVisible()

    await expect(
      page.locator('main ul li'),
    ).toHaveCount(5)

    await expect(
      page.getByText(credentials.username, {
        exact: true,
      }),
    ).toBeVisible()

    await expect(page).toHaveURL(
      /\/history$/,
    )

    await expectNoHorizontalOverflow(page)

    // Resize back to desktop.
    await page.setViewportSize({
      width: 1440,
      height: 900,
    })

    await expectOperationRows(
      page,
      operations.slice(0, 5),
    )

    await expect(
      page.locator('main ul'),
    ).toBeHidden()

    await expectNoHorizontalOverflow(page)
  })

  test('preserves mobile authentication between workspace and public benchmark pages', async ({
    page,
    request,
  }) => {
    await page.setViewportSize({
      width: 390,
      height: 844,
    })

    const { credentials } =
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

    await page.getByRole('navigation', {
      name: 'Workspace navigation',
    }).getByRole('link', {
      name: 'Benchmarks',
      exact: true,
    }).click()

    await expect(page).toHaveURL(
      /\/benchmarks$/,
    )

    await expect(
      page.getByRole('heading', {
        name: 'Performance Benchmarks',
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByText(credentials.username, {
        exact: true,
      }),
    ).toBeVisible()

    await expect(
      page.getByRole('button', {
        name: 'Log out',
      }),
    ).toBeVisible()

    await expectNoHorizontalOverflow(page)

    await page.getByRole('navigation', {
      name: 'Public navigation',
    }).getByRole('link', {
      name: 'Dashboard',
      exact: true,
    }).click()

    await expect(page).toHaveURL(
      /\/dashboard$/,
    )

    await expectStatistics(
      page,
      3,
      2,
      1,
    )

    await expectWorkspaceNavigation(page)

    await expectNoHorizontalOverflow(page)
  })
})
