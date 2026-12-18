import { describe, expect, it } from 'vitest'

import {
  formatNumber,
  formatDateTime,
  formatPercentage,
} from './formatters'

describe('formatNumber', () => {
  it.each([
    { value: 0, expected: '0' },
    { value: 999, expected: '999' },
    { value: 1000, expected: '1,000' },
    { value: 1234567, expected: '1,234,567' },
    { value: -1234567, expected: '-1,234,567' },
    { value: 1234.5, expected: '1,234.5' },
  ])('formats $value as $expected', ({
    value,
    expected,
  }) => {
    expect(formatNumber(value)).toBe(expected)
  })
})

describe('formatDateTime', () => {
  it('formats a morning date and time', () => {
    const result = formatDateTime(
      '2026-12-18T09:30:00',
    )

    expect(
      result.replace(/\s+/g, ' '),
    ).toBe('Dec 18, 2026, 9:30 AM')
  })

  it('formats an evening date and time', () => {
    const result = formatDateTime(
      '2026-12-18T18:05:00',
    )

    expect(
      result.replace(/\s+/g, ' '),
    ).toBe('Dec 18, 2026, 6:05 PM')
  })

  it('formats equivalent timestamps consistently', () => {
    const utc = formatDateTime(
      '2026-12-18T09:30:00Z',
    )

    const offset = formatDateTime(
      '2026-12-18T17:30:00+08:00',
    )

    expect(utc).toBe(offset)
    expect(utc).not.toBe('Unknown date')
  })

  it.each([
    '',
    'not-a-date',
    '2026-13-01T00:00:00',
  ])('handles invalid date: %j', (value) => {
    expect(
      formatDateTime(value),
    ).toBe('Unknown date')
  })
})

describe('formatPercentage', () => {
  it.each([
    { value: 0, total: 0, expected: '0.0%' },
    { value: 10, total: 0, expected: '0.0%' },
    { value: 0, total: 10, expected: '0.0%' },
    { value: 1, total: 2, expected: '50.0%' },
    { value: 1, total: 3, expected: '33.3%' },
    { value: 2, total: 3, expected: '66.7%' },
    { value: 10, total: 10, expected: '100.0%' },
    { value: 1, total: 8, expected: '12.5%' },
  ])('formats $value / $total as $expected', ({
    value,
    total,
    expected,
  }) => {
    expect(
      formatPercentage(value, total),
    ).toBe(expected)
  })
})