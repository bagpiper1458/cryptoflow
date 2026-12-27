// @vitest-environment jsdom

import '../../test/setup'
import { fireEvent, render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import MatrixJobForm from './MatrixJobForm'

const fields = () => ({
  type: screen.getByRole('combobox', { name: 'Matrix type' }),
  dimension: screen.getByRole('combobox', { name: 'Dimension' }),
  count: screen.getByRole('spinbutton', { name: 'Vector count' }),
  fixture: screen.getByRole('combobox', { name: 'Fixture' }),
})
const options = (element: HTMLElement) =>
  within(element).getAllByRole('option').map(option => option.textContent)

describe('MatrixJobForm', () => {
  it('offers only supported choices and submits the approved defaults', async () => {
    const submit = vi.fn()
    render(<MatrixJobForm pending={null} coolingDown={false} onSubmit={submit} />)
    const { type, dimension, count, fixture } = fields()
    expect(options(type)).toEqual(['TOEPLITZ', 'CIRCULANT'])
    expect(options(dimension)).toEqual(['64', '128', '256', '512'])
    expect(options(fixture)).toEqual(['STANDARD_1', 'IDENTITY'])
    expect(count).toHaveValue(16)
    await userEvent.click(screen.getByRole('button', { name: 'Submit job' }))
    expect(submit).toHaveBeenCalledExactlyOnceWith({
      matrixType: 'TOEPLITZ', dimension: 128, vectorCount: 16, fixtureId: 'STANDARD_1',
    })
  })

  it.each([1, 256])('sends an integer count at the boundary %i and keeps the controls', async value => {
    const user = userEvent.setup()
    const submit = vi.fn()
    render(<MatrixJobForm pending={null} coolingDown={false} onSubmit={submit} />)
    const { type, dimension, count, fixture } = fields()
    await user.selectOptions(type, 'CIRCULANT')
    await user.selectOptions(dimension, '512')
    await user.selectOptions(fixture, 'IDENTITY')
    await user.clear(count)
    await user.type(count, String(value) + '{Enter}')
    expect(submit).toHaveBeenCalledExactlyOnceWith({
      matrixType: 'CIRCULANT', dimension: 512, vectorCount: value, fixtureId: 'IDENTITY',
    })
    expect(dimension).toHaveValue('512')
    expect(count).toHaveValue(value)
  })

  it.each(['', '0', '-1', '257', '1.5', '1e2'])('rejects "%s" with a linked field error', value => {
    const submit = vi.fn()
    render(<MatrixJobForm pending={null} coolingDown={false} onSubmit={submit} />)
    const { count } = fields()
    fireEvent.change(count, { target: { value } })
    fireEvent.submit(screen.getByRole('form'))
    expect(submit).not.toHaveBeenCalled()
    expect(count).toHaveFocus()
    expect(count).toHaveAttribute('aria-invalid', 'true')
    expect(count).toHaveAccessibleDescription(/whole number from 1 to 256/)
    fireEvent.change(count, { target: { value: '16' } })
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  it.each([
    { pending: 'submit', coolingDown: false },
    { pending: 'cancel', coolingDown: false },
    { pending: null, coolingDown: true },
  ] as const)('prevents even direct form submission while busy %o', props => {
    const submit = vi.fn()
    render(<MatrixJobForm {...props} onSubmit={submit} />)
    expect(screen.getByRole('button')).toBeDisabled()
    fireEvent.submit(screen.getByRole('form'))
    expect(submit).not.toHaveBeenCalled()
    if (props.coolingDown) expect(screen.getByRole('status')).toHaveTextContent(/paused/)
  })
})
