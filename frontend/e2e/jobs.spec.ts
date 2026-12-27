import { test, expect } from '@playwright/test'

import { loginThroughUI, registerTestUser } from './helpers/auth.ts'
import { getHistory, startWorkspace } from './helpers/operations.ts'
import {
  details, expectResult, jobRow, jobsPath, openJobs, ownedJob,
  readPage, sampleJob, seedPage, submitJob, unknownJobId,
} from './helpers/jobs.ts'

test.describe('Matrix jobs', () => {
  test('opens the empty workspace and validates both matrix strategies through the UI', async ({
    page, request,
  }) => {
    const { accessToken } = await startWorkspace(page, request)
    const data = await openJobs(page)
    expect(data.jobs).toEqual([])
    expect(data.activeCount).toBe(0)
    await expect(page.getByText('No jobs yet')).toBeVisible()
    const breadcrumb = page.getByRole('navigation', { name: 'Breadcrumb' })
    await expect(breadcrumb.getByRole('link', { name: 'Dashboard' })).toHaveAttribute('href', '/dashboard')
    await expect(breadcrumb.locator('[aria-current="page"]')).toHaveText('Matrix Jobs')

    const form = page.getByRole('form', { name: 'New verification' })
    const type = form.getByLabel('Matrix type')
    const dimension = form.getByLabel('Dimension')
    const fixture = form.getByLabel('Fixture')
    const count = form.getByRole('spinbutton', { name: 'Vector count' })
    await expect(type).toHaveValue('TOEPLITZ')
    await expect(type.getByRole('option')).toHaveText(['TOEPLITZ', 'CIRCULANT'])
    await expect(dimension).toHaveValue('128')
    await expect(dimension.getByRole('option')).toHaveText(['64', '128', '256', '512'])
    await expect(fixture).toHaveValue('STANDARD_1')
    await expect(fixture.getByRole('option')).toHaveText(['STANDARD_1', 'IDENTITY'])
    await expect(count).toHaveValue('16')
    let posts = 0
    page.on('request', req => {
      if (req.method() === 'POST' && new URL(req.url()).pathname === jobsPath + '/matrix') posts++
    })
    await count.fill('257')
    await form.getByRole('button', { name: 'Submit job' }).click()
    await expect(form.getByRole('alert')).toContainText('1 to 256')
    await expect(count).toBeFocused()
    expect(posts).toBe(0)

    await count.fill('2')
    await dimension.selectOption('64')
    await fixture.selectOption('IDENTITY')
    const first = await submitJob(page, sampleJob)
    await type.selectOption('CIRCULANT')
    await fixture.selectOption('STANDARD_1')
    await count.fill('3')
    const secondCommand = {
      ...sampleJob, matrixType: 'CIRCULANT', fixtureId: 'STANDARD_1', vectorCount: 3,
    } as const
    const second = await submitJob(page, secondCommand)
    expect(second).not.toBe(first)
    expect(posts).toBe(2)
    await jobRow(page, first).click()
    await expectResult(page, first, sampleJob)
    await jobRow(page, second).click()
    await expectResult(page, second, secondCommand)
    const snapshot = await ownedJob(request, accessToken, second)
    expect(snapshot.status).toBe('SUCCEEDED')
    expect(await details(page).locator('time').evaluateAll(nodes => nodes.map(n => n.getAttribute('datetime'))))
      .toEqual([snapshot.submittedAt, snapshot.startedAt, snapshot.completedAt, snapshot.expiresAt])
    expect((await getHistory(request, accessToken)).totalElements).toBe(0)
  })

  test('filters, traverses real server pages and reconciles a manual refresh', async ({
    page, request,
  }) => {
    const { accessToken } = await startWorkspace(page, request)
    const ids = await seedPage(request, accessToken)
    const initial = await openJobs(page)
    expect(initial.jobs.map(j => j.jobId).sort()).toEqual([...ids].sort())
    const selected = initial.jobs[0].jobId
    await jobRow(page, selected).click()
    const status = page.getByRole('combobox', { name: 'Status', exact: true })
    const filtered = await readPage(page, () => status.selectOption('FAILED'), 0, 10, 'FAILED')
    expect(filtered.totalElements).toBe(0)
    await expect(page.getByText('No matching jobs')).toBeVisible()
    await expectResult(page, selected, sampleJob)
    const success = await readPage(page, () => status.selectOption('SUCCEEDED'), 0, 10, 'SUCCEEDED')
    expect(success.jobs.map(job => job.status)).toEqual(Array(5).fill('SUCCEEDED'))
    await readPage(page, () => status.selectOption(''))
    const updated = await readPage(page, () => page.getByRole('button', { name: 'Refresh' }).click())
    expect(updated.jobs).toEqual(initial.jobs)
    const size = page.getByLabel('Rows per page')
    await expect(size).toHaveValue('10')
    await page.getByLabel('Dimension').selectOption(String(sampleJob.dimension))
    await page.getByLabel('Fixture').selectOption(sampleJob.fixtureId)
    await page.getByLabel('Vector count').fill(String(sampleJob.vectorCount))
    const sixth = await submitJob(page, sampleJob)
    const first = await readPage(page, () => size.selectOption('5'), 0, 5)
    expect(first).toMatchObject({ totalElements: 6, totalPages: 2, hasNext: true, activeCount: 0 })
    expect(first.jobs).toHaveLength(5)
    const next = page.getByRole('button', { name: 'Next page' })
    const previous = page.getByRole('button', { name: 'Previous page' })
    await expect(previous).toBeDisabled()
    await expect(next).toBeEnabled()
    const pinned = first.jobs[0].jobId
    await jobRow(page, pinned).click()
    const last = await readPage(page, () => next.click(), 1, 5)
    expect(last.jobs).toHaveLength(1)
    expect(last.hasNext).toBe(false)
    expect([...first.jobs, ...last.jobs].map(j => j.jobId).sort()).toEqual([...ids, sixth].sort())
    await expect(next).toBeDisabled()
    await expect(previous).toBeEnabled()
    await expectResult(page, pinned, sampleJob)
    expect((await readPage(page, () => previous.click(), 0, 5)).jobs).toEqual(first.jobs)
    await expect(jobRow(page, pinned)).toHaveAttribute('aria-pressed', 'true')
  })

  test('clears the workspace on logout and conceals foreign jobs from a second owner', async ({
    page, request,
  }) => {
    const owner = await startWorkspace(page, request)
    await openJobs(page)
    const id = await submitJob(page, {
      ...sampleJob, dimension: 128, vectorCount: 16, fixtureId: 'STANDARD_1',
    })
    const original = await ownedJob(request, owner.accessToken, id)
    expect(original.status).toBe('SUCCEEDED')
    await page.getByRole('button', { name: 'Log out' }).click()
    await expect(page).toHaveURL(/\/login$/)
    await expect(page.getByText(id, { exact: true })).toHaveCount(0)
    await page.goto('/jobs')
    await expect(page).toHaveURL(/\/login$/)
    const second = await loginThroughUI(page, await registerTestUser(request))
    const list = await openJobs(page)
    expect(list.jobs).toEqual([])
    expect(list.totalElements).toBe(0)
    await expect(page.getByText('No jobs yet')).toBeVisible()
    await expect(page.getByText(id, { exact: true })).toHaveCount(0)

    const headers = { Authorization: `Bearer ${second.accessToken}` }
    for (const target of [id, unknownJobId]) {
      const path = `${jobsPath}/${target}`
      for (const response of [
        await request.get(path, { headers }),
        await request.post(path + '/cancel', { headers }),
      ]) {
        expect(response.status()).toBe(404)
        expect((await response.json()).code).toBe('JOB_NOT_FOUND')
        expect(response.headers()['cache-control']).toContain('no-store')
      }
    }
    expect(await ownedJob(request, owner.accessToken, id)).toEqual(original)
  })
})
