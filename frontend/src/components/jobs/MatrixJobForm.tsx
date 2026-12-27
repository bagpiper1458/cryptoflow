import { useState, type FormEvent } from 'react'
import { Grid3X3, LoaderCircle, Play } from 'lucide-react'

import { dimensions, fixtures, matrixTypes, type MatrixJobRequest } from '../../types/jobs'

interface MatrixJobFormProps {
  onSubmit: (request: MatrixJobRequest) => void
  pending: 'submit' | 'cancel' | null
  coolingDown: boolean
}

const field = 'mt-2 block h-11 w-full min-w-0 rounded-lg border border-border ' +
  'bg-background px-3 font-normal text-foreground focus-visible:outline-2 focus-visible:outline-primary'

export default function MatrixJobForm({ onSubmit, pending, coolingDown }: MatrixJobFormProps) {
  const [vectors, setVectors] = useState('16')
  const [invalid, setInvalid] = useState(false)
  const busy = pending !== null || coolingDown

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (busy) return

    const values = new FormData(event.currentTarget)
    const matrixType = matrixTypes.find(type => type === values.get('matrixType'))
    const dimension = dimensions.find(size => String(size) === values.get('dimension'))
    const fixtureId = fixtures.find(id => id === values.get('fixtureId'))
    const vectorCount = Number(vectors)
    if (!/^\d+$/.test(vectors) || vectorCount < 1 || vectorCount > 256) {
      setInvalid(true)
      event.currentTarget.querySelector('input')?.focus()
      return
    }
    if (matrixType && dimension && fixtureId) {
      onSubmit({ matrixType, dimension, vectorCount, fixtureId })
    }
  }

  return (
    <form
      aria-labelledby="new-job"
      className="rounded-xl border border-border bg-surface p-4 sm:p-6"
      onSubmit={submit}
      noValidate
    >
      <h2 id="new-job" className="flex items-center gap-2 text-lg font-semibold">
        <Grid3X3 aria-hidden="true" className="size-5 text-primary" />
        New verification
      </h2>
      <div className="mt-4 grid gap-4 text-sm font-medium sm:grid-cols-2
        xl:grid-cols-[1.25fr_1fr_1fr_1.25fr_auto] xl:items-end">
        <label className="min-w-0">
          Matrix type
          <select name="matrixType" className={field} defaultValue="TOEPLITZ">
            {matrixTypes.map(type => <option key={type}>{type}</option>)}
          </select>
        </label>
        <label className="min-w-0">
          Dimension
          <select name="dimension" className={field} defaultValue="128">
            {dimensions.map(size => <option key={size}>{size}</option>)}
          </select>
        </label>
        <label className="min-w-0">
          Vector count
          <input
            className={field}
            type="number"
            inputMode="numeric"
            min={1}
            max={256}
            step={1}
            required
            value={vectors}
            onChange={event => {
              setVectors(event.target.value)
              setInvalid(false)
            }}
            aria-invalid={invalid}
            aria-describedby={invalid ? 'vector-error' : undefined}
          />
        </label>
        <label className="min-w-0">
          Fixture
          <select name="fixtureId" className={field} defaultValue="STANDARD_1">
            {fixtures.map(id => <option key={id}>{id}</option>)}
          </select>
        </label>
        <button
          type="submit"
          disabled={busy}
          className="inline-flex h-11 items-center justify-center gap-2 rounded-lg
            bg-primary px-5 font-semibold text-background transition-colors
            hover:bg-primary-hover disabled:opacity-60 sm:col-span-2 xl:col-span-1"
        >
          {pending === 'submit' ? (
            <><LoaderCircle aria-hidden="true" className="size-4 motion-safe:animate-spin" />Submitting…</>
          ) : (
            <><Play aria-hidden="true" className="size-4" />Submit job</>
          )}
        </button>
      </div>
      {invalid && (
        <p role="alert" id="vector-error" className="mt-3 text-sm text-red-300">
          Enter a whole number from 1 to 256 for the vector count.
        </p>
      )}
      {coolingDown && (
        <p role="status" className="mt-3 text-sm text-amber-300">
          Submissions and cancellations are paused until the rate limit resets.
        </p>
      )}
    </form>
  )
}
