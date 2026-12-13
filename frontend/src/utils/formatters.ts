const numberFormatter = new Intl.NumberFormat('en-US')

const dateTimeFormatter = new Intl.DateTimeFormat('en-US', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

export function formatNumber(value: number): string {
  return numberFormatter.format(value)
}

export function formatDateTime(value: string): string {
  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return 'Unknown date'
  }

  return dateTimeFormatter.format(date)
}

export function formatPercentage(
  value: number,
  total: number,
): string {
  if (total === 0) {
    return '0.0%'
  }

  return `${((value / total) * 100).toFixed(1)}%`
}