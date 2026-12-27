import { expect, type APIRequestContext, type Page } from '@playwright/test'
import type {
  JobPageResponse, JobStatusResponse, MatrixJobRequest,
} from '../../src/types/jobs.ts'
import { matchesApiResponse } from './auth.ts'

export const jobsPath = '/api/v1/jobs'
export const unknownJobId = '00000000-0000-4000-8000-000000000001'
export const sampleJob: MatrixJobRequest = {
  matrixType: 'TOEPLITZ', dimension: 64, vectorCount: 2, fixtureId: 'IDENTITY',
}

export function jobRow(page: Page, id: string) {
  return page.getByRole('button', { name: `View details for ${id}`, exact: true })
}

export function details(page: Page) {
  return page.getByRole('region', { name: 'Job details' })
}

export async function readPage(
  page: Page,
  action: () => Promise<unknown>,
  index = 0,
  size = 10,
  status?: JobStatusResponse['status'],
): Promise<JobPageResponse> {
  const [response] = await Promise.all([
    page.waitForResponse(r => matchesApiResponse(r, 'GET', jobsPath)),
    action(),
  ])
  expect(response.status()).toBe(200)
  const params = new URL(response.url()).searchParams
  expect([...params]).toEqual([
    ['page', String(index)], ['size', String(size)],
    ...(status ? [['status', status]] : []),
  ])
  const result: JobPageResponse = await response.json()
  expect(result.page).toBe(index)
  expect(result.size).toBe(size)
  await expect(page.getByRole('button', { name: /^View details for / }))
    .toHaveCount(result.jobs.length)
  for (const job of result.jobs) await expect(jobRow(page, job.jobId)).toBeVisible()
  return result
}

export async function openJobs(page: Page) {
  const link = page.getByRole('navigation', { name: 'Workspace navigation' })
    .getByRole('link', { name: 'Jobs', exact: true })
  const data = await readPage(page, () => link.click())
  await expect(page).toHaveURL(/\/jobs$/)
  await expect(link).toHaveAttribute('aria-current', 'page')
  await expect(page.getByRole('heading', { name: 'Matrix Jobs', exact: true })).toBeVisible()
  return data
}

function acceptedId(data: unknown, location?: string): string {
  expect(data).toEqual({
    jobType: 'MATRIX_VERIFICATION',
    jobId: expect.stringMatching(/^[\da-f]{8}-(?:[\da-f]{4}-){3}[\da-f]{12}$/),
  })
  const { jobId } = data as { jobId: string }
  expect(location).toBe(`${jobsPath}/${jobId}`)
  return jobId
}

export async function submitJob(page: Page, command: MatrixJobRequest) {
  const [response] = await Promise.all([
    page.waitForResponse(r => matchesApiResponse(r, 'POST', jobsPath + '/matrix')),
    page.getByRole('button', { name: 'Submit job' }).click(),
  ])
  expect(response.status()).toBe(202)
  expect(response.request().postDataJSON()).toEqual(command)
  const id = acceptedId(await response.json(), response.headers().location)
  await expect(page.getByText(`Submission accepted. Job ID ${id}`)).toBeVisible()
  // The first list can already contain a terminal snapshot.
  await expect(jobRow(page, id)).toContainText('Succeeded')
  return id
}

export async function expectResult(page: Page, id: string, command: MatrixJobRequest) {
  const panel = details(page)
  await expect(panel.getByText(id, { exact: true })).toBeVisible()
  await expect(panel.getByText('Succeeded')).toBeVisible()
  await expect(panel.getByText('All comparisons matched')).toBeVisible()
  await expect(panel.locator('dd').filter({ hasNot: page.locator('time') })).toHaveText([
    command.matrixType, String(command.dimension), String(command.vectorCount),
  ])
  await expect(panel.getByRole('button', { name: 'Cancel job' })).toHaveCount(0)
  for (const label of ['Submitted', 'Started', 'Completed', 'Expires']) {
    await expect(panel.getByText(label, { exact: true })).toBeVisible()
  }
  const times = panel.locator('time')
  await expect(times).toHaveCount(4)
  expect(await times.evaluateAll(nodes => nodes.every(node =>
    !!node.textContent && Number.isFinite(Date.parse(node.getAttribute('datetime') ?? '')),
  ))).toBe(true)
}

export async function ownedJob(request: APIRequestContext, token: string, id: string) {
  const response = await request.get(`${jobsPath}/${id}`, {
    headers: { Authorization: `Bearer ${token}` },
  })
  expect(response.status()).toBe(200)
  const snapshot: JobStatusResponse = await response.json()
  expect(snapshot.jobId).toBe(id)
  return snapshot
}

// One outstanding job at a time keeps fixtures below both admission limits.
export async function seedPage(request: APIRequestContext, token: string) {
  const ids: string[] = []
  for (let index = 0; index < 5; index++) {
    const response = await request.post(jobsPath + '/matrix', {
      headers: { Authorization: `Bearer ${token}` }, data: sampleJob,
    })
    expect(response.status()).toBe(202)
    const id = acceptedId(await response.json(), response.headers().location)
    await expect.poll(async () => (await ownedJob(request, token, id)).status,
      { intervals: [250, 500, 1000, 2000] }).toBe('SUCCEEDED')
    ids.push(id)
  }
  return ids
}
