import {
  useState,
  type ReactNode,
} from 'react'

import ComparisonChart from
  '../components/benchmarks/ComparisonChart'

import { benchmarkResults } from
  '../data/benchmarkResults'

type MatrixMode =
  keyof typeof benchmarkResults.matrix

type Metric = 'latency' | 'allocation'

const matrixModes = [
  {
    value: 'evaluation',
    label: 'Repeated evaluation',
  },
  {
    value: 'preparation',
    label: 'Preparation',
  },
  {
    value: 'endToEnd',
    label: 'Single-use end-to-end',
  },
] as const

const colors = {
  naive: '#94a3b8',
  dynamic: '#38bdf8',
  jca: '#a78bfa',
}

const matrixSeries = [
  {
    key: 'naive',
    name: 'Naive',
    color: colors.naive,
  },
  {
    key: 'dynamic',
    name: 'Dynamic',
    color: colors.dynamic,
  },
]

const aesSeries = [
  ...matrixSeries,
  {
    key: 'jca',
    name: 'JCA',
    color: colors.jca,
  },
]

const selectClass =
  'rounded-lg border border-border ' +
  'bg-background px-3 py-2 text-sm ' +
  'outline-none focus:border-primary'

const tableCellClass =
  'px-4 py-3 text-sm whitespace-nowrap'

function format(
  value: number,
  digits = 3,
) {
  return value.toLocaleString('en-US', {
    minimumFractionDigits: digits,
    maximumFractionDigits: digits,
  })
}

function speedup(
  naive: number,
  dynamic: number,
) {
  return naive / dynamic
}

function Section({
  title,
  description,
  children,
}: {
  title: string
  description?: string
  children: ReactNode
}) {
  return (
    <section
      className="min-w-0 space-y-5 rounded-xl
        border border-border bg-surface p-4 sm:p-6"
    >
      <div>
        <h2 className="text-xl font-semibold">
          {title}
        </h2>

        {description && (
          <p className="mt-2 text-sm leading-relaxed text-muted">
            {description}
          </p>
        )}
      </div>

      {children}
    </section>
  )
}

function SummaryCard({
  label,
  value,
  description,
}: {
  label: string
  value: string
  description: string
}) {
  return (
    <div
      className="min-w-0 space-y-2 rounded-xl
        border border-border bg-surface p-4 sm:p-5"
    >
      <p className="text-sm text-muted">
        {label}
      </p>

      <p
        className="break-words text-2xl font-bold
          text-primary sm:text-3xl"
      >
        {value}
      </p>

      <p className="text-xs leading-relaxed text-muted">
        {description}
      </p>
    </div>
  )
}

function ResearchOverview() {
  const evaluation =
    benchmarkResults.matrix.evaluation

  const peak = evaluation.reduce(
    (best, current) =>
      speedup(
        current.naive.meanNs,
        current.dynamic.meanNs,
      ) >
      speedup(
        best.naive.meanNs,
        best.dynamic.meanNs,
      )
        ? current
        : best,
  )

  const peakSpeedup = speedup(
    peak.naive.meanNs,
    peak.dynamic.meanNs,
  )

  const reduction =
    (1 - peak.dynamic.meanNs / peak.naive.meanNs) * 100

  return (
    <>
      <header className="max-w-4xl space-y-4">
        <p
          className="text-sm font-medium
            uppercase tracking-wider text-primary"
        >
          Research &amp; Benchmarking
        </p>

        <h1
          className="text-3xl font-bold
            tracking-tight sm:text-4xl"
        >
          Performance Benchmarks
        </h1>

        <p className="leading-relaxed text-muted">
          Explore the performance characteristics of
          recursive Dynamic Multiplication over GF(2⁸)
          and its integration into experimental AES-128.
          All results are derived from archived JMH
          measurements.
        </p>
      </header>

      <div
        className="grid gap-4 sm:grid-cols-2
          xl:grid-cols-4"
      >
        <SummaryCard
          label="Peak matrix speedup"
          value={`${format(peakSpeedup, 2)}×`}
          description={
            `Repeated evaluation, N = ${peak.size}`
          }
        />

        <SummaryCard
          label="Latency reduction"
          value={`${format(reduction, 2)}%`}
          description="Relative to the naive Java baseline"
        />

        <SummaryCard
          label="Dynamic complexity"
          value="O(n¹·⁵⁸⁵)"
          description="Recursive matrix-vector evaluation"
        />

        <SummaryCard
          label="Benchmark configurations"
          value={String(
            benchmarkResults.configurationCount,
          )}
          description={
            `${benchmarkResults.observationCount} ` +
            'primary measurement observations'
          }
        />
      </div>

      <Section
        title="Research Overview"
        description="Dynamic Multiplication reduces the number of finite-field multiplications at the cost of additional preparation and storage."
      >
        <div
          className="grid gap-4
            md:grid-cols-2"
        >
          <div
            className="space-y-3 rounded-lg
              border border-border p-4"
          >
            <h3 className="font-semibold">
              Naive Multiplication
            </h3>

            <p className="text-2xl font-bold">
              O(n²)
            </p>

            <p className="text-sm text-muted">
              Direct structured matrix-vector evaluation
              with relatively low preparation cost.
            </p>
          </div>

          <div
            className="space-y-3 rounded-lg
              border border-primary/30 p-4"
          >
            <h3 className="font-semibold text-primary">
              Dynamic Multiplication
            </h3>

            <p className="text-2xl font-bold">
              O(n<sup>log₂3</sup>)
            </p>

            <p className="text-sm text-muted">
              Recursive coefficient preparation and
              three-way subproblem decomposition.
              Intended for reusable structured matrices.
            </p>
          </div>
        </div>

        <p className="text-sm leading-relaxed text-muted">
          Both implementations support Toeplitz and
          circulant matrices. The archived performance
          experiments measure circulant matrices only.
          Theoretical operation counts do not directly
          establish runtime speedup.
        </p>
      </Section>
    </>
  )
}

function MatrixPerformance() {
  const [mode, setMode] =
    useState<MatrixMode>('evaluation')

  const [metric, setMetric] =
    useState<Metric>('latency')

  const rows = benchmarkResults.matrix[mode]

  const modeLabel = matrixModes.find(
    (item) => item.value === mode,
  )?.label

  const isLatency = metric === 'latency'

  const unit = isLatency ? 'μs/op' : 'B/op'

  const chartData = rows.map((row) => ({
    label: String(row.size),
    naive: isLatency
      ? row.naive.meanNs / 1000
      : row.naive.allocationBytes,
    dynamic: isLatency
      ? row.dynamic.meanNs / 1000
      : row.dynamic.allocationBytes,
  }))

  const speedupData = rows.map((row) => ({
    label: String(row.size),
    ratio: speedup(
      row.naive.meanNs,
      row.dynamic.meanNs,
    ),
  }))

  return (
    <Section
      title="Matrix Performance"
      description="Fixed circulant matrix benchmarks over GF(2⁸), comparing the existing naive and Dynamic Multiplication implementations."
    >
      <div className="flex flex-wrap gap-4">
        <label className="space-y-2">
          <span className="block text-sm text-muted">
            Benchmark workload
          </span>

          <select
            className={selectClass}
            value={mode}
            onChange={(event) =>
              setMode(event.target.value as MatrixMode)
            }
          >
            {matrixModes.map((item) => (
              <option
                key={item.value}
                value={item.value}
              >
                {item.label}
              </option>
            ))}
          </select>
        </label>

        <label className="space-y-2">
          <span className="block text-sm text-muted">
            Measurement
          </span>

          <select
            className={selectClass}
            value={metric}
            onChange={(event) =>
              setMetric(event.target.value as Metric)
            }
          >
            <option value="latency">
              Execution time
            </option>
            <option value="allocation">
              Memory allocation
            </option>
          </select>
        </label>
      </div>

      <div>
        <h3 className="font-semibold">
          {modeLabel} — {unit}
        </h3>

        <p className="text-xs text-muted">
          Lower is better · Horizontal axis: matrix size N
        </p>

        <ComparisonChart
          data={chartData}
          series={matrixSeries}
          unit={unit}
        />
      </div>

      <div className="overflow-x-auto">
        <table className="w-full text-left">
          <caption className="sr-only">
            Matrix benchmark measurements
          </caption>

          <thead
            className="border-y border-border
              text-muted"
          >
            <tr>
              {[
                'N',
                `Naive (${unit})`,
                `Dynamic (${unit})`,
                'Time speedup',
              ].map((heading) => (
                <th
                  key={heading}
                  scope="col"
                  className={tableCellClass}
                >
                  {heading}
                </th>
              ))}
            </tr>
          </thead>

          <tbody className="divide-y divide-border">
            {rows.map((row) => {
              const ratio = speedup(
                row.naive.meanNs,
                row.dynamic.meanNs,
              )

              return (
                <tr key={row.size}>
                  <td className={tableCellClass}>
                    {row.size}
                  </td>

                  <td className={tableCellClass}>
                    {isLatency
                      ? `${format(row.naive.meanNs / 1000, 4)} ± ${format(row.naive.errorNs / 1000, 4)}`
                      : format(row.naive.allocationBytes, 2)}
                  </td>

                  <td className={tableCellClass}>
                    {isLatency
                      ? `${format(row.dynamic.meanNs / 1000, 4)} ± ${format(row.dynamic.errorNs / 1000, 4)}`
                      : format(row.dynamic.allocationBytes, 2)}
                  </td>

                  <td
                    className={`${tableCellClass}
                      ${ratio >= 1
                        ? 'text-success'
                        : 'text-warning'
                      }`}
                  >
                    {format(ratio, 3)}×
                  </td>
                </tr>
              )
            })}
          </tbody>
        </table>
      </div>

      <div>
        <h3 className="font-semibold">
          Relative Execution Time Speedup
        </h3>

        <p className="text-xs text-muted">
          Naive time / Dynamic time · Above 1× favors Dynamic
        </p>

        <ComparisonChart
          data={speedupData}
          series={[
            {
              key: 'ratio',
              name: 'Speedup',
              color: colors.dynamic,
            },
          ]}
          unit="×"
        />
      </div>

      <div
        className="rounded-lg border border-border
          bg-background/40 p-4 text-sm leading-relaxed
          text-muted"
      >
        {mode === 'evaluation' &&
          'Repeated evaluation benefits from reusing a prepared matrix. The largest observed speedup occurs at N = 256.'}

        {mode === 'preparation' &&
          'Dynamic Multiplication requires more expensive coefficient preparation. Reusing the prepared matrix is important to its performance trade-off.'}

        {mode === 'endToEnd' &&
          'Single-use Dynamic Multiplication is slower at N = 4 but faster at the four larger tested sizes. Independently measured preparation and evaluation times are not necessarily additive.'}

        <p className="mt-3">
          {isLatency
            ? 'The table reports means ± JMH score errors. These error bounds are not confidence intervals for the speedup ratio.'
            : 'Allocation in B/op measures allocation traffic, not retained object size or peak heap usage.'}
        </p>
      </div>
    </Section>
  )
}

function AmortizationAnalysis() {
  const [size, setSize] = useState(256)

  const [reuseCount, setReuseCount] =
    useState(10)

  const preparation =
    benchmarkResults.matrix.preparation.find(
      (row) => row.size === size,
    )

  const evaluation =
    benchmarkResults.matrix.evaluation.find(
      (row) => row.size === size,
    )

  if (!preparation || !evaluation) {
    return null
  }

  const naiveAverage =
    preparation.naive.meanNs / reuseCount +
    evaluation.naive.meanNs

  const dynamicAverage =
    preparation.dynamic.meanNs / reuseCount +
    evaluation.dynamic.meanNs

  const modelSpeedup =
    naiveAverage / dynamicAverage

  const evaluationSavings =
    evaluation.naive.meanNs -
    evaluation.dynamic.meanNs

  const crossover = evaluationSavings > 0
    ? (
        preparation.dynamic.meanNs -
        preparation.naive.meanNs
      ) / evaluationSavings
    : null

  const chartData = [1, 10, 100, 1000].map(
    (count) => ({
      label: String(count),
      naive: (
        preparation.naive.meanNs / count +
        evaluation.naive.meanNs
      ) / 1000,
      dynamic: (
        preparation.dynamic.meanNs / count +
        evaluation.dynamic.meanNs
      ) / 1000,
    }),
  )

  return (
    <Section
      title="Amortized Preparation Cost"
      description="Explore a mean-based mathematical model for reusing the same prepared matrix across multiple input vectors."
    >
      <div
        className="rounded-lg bg-background/60
          p-4 text-sm"
      >
        <p className="font-mono">
          T(K) = P + K × E
        </p>

        <p className="mt-2 font-mono">
          Average cost = P / K + E
        </p>

        <p className="mt-2 text-xs text-muted">
          P: preparation time · E: evaluation time
          · K: number of vectors
        </p>
      </div>

      <label className="block space-y-2">
        <span className="text-sm text-muted">
          Matrix size
        </span>

        <select
          className={`${selectClass} ml-3`}
          value={size}
          onChange={(event) =>
            setSize(Number(event.target.value))
          }
        >
          {benchmarkResults.matrix.evaluation.map(
            (row) => (
              <option
                key={row.size}
                value={row.size}
              >
                N = {row.size}
              </option>
            ),
          )}
        </select>
      </label>

      <label className="block space-y-2">
        <span className="text-sm text-muted">
          Matrix reuse count: K = {reuseCount}
        </span>

        <input
          type="range"
          min={1}
          max={1000}
          step={1}
          value={reuseCount}
          onChange={(event) =>
            setReuseCount(Number(event.target.value))
          }
          className="w-full accent-sky-400"
        />
      </label>

      <div className="grid grid-cols-4 gap-2">
        {[1, 10, 100, 1000].map((count) => (
          <button
            key={count}
            type="button"
            aria-pressed={reuseCount === count}
            onClick={() => setReuseCount(count)}
            className={`rounded-lg border px-2 py-2
              text-xs font-medium ${
                reuseCount === count
                  ? 'border-primary bg-primary/10 text-primary'
                  : 'border-border hover:bg-surface-hover'
              }`}
          >
            {count}
          </button>
        ))}
      </div>

      <div
        className="grid gap-3
          sm:grid-cols-2 xl:grid-cols-3"
      >
        <SummaryCard
          label="Naive average"
          value={`${format(naiveAverage / 1000)} μs`}
          description="Estimated cost per vector"
        />

        <SummaryCard
          label="Dynamic average"
          value={`${format(dynamicAverage / 1000)} μs`}
          description="Estimated cost per vector"
        />

        <SummaryCard
          label="Modeled speedup"
          value={`${format(modelSpeedup, 3)}×`}
          description="Estimate, not a direct measurement"
        />
      </div>

      <ComparisonChart
        data={chartData}
        series={matrixSeries}
        unit="μs/vector"
      />

      <p className="text-sm text-muted">
        Horizontal axis: reuse count K.
        Continuous crossover estimate:{' '}
        {crossover === null
          ? 'Not applicable'
          : format(crossover)}
        .
      </p>

      <p
        className="rounded-lg border border-warning/30
          bg-warning/5 p-4 text-sm leading-relaxed"
      >
        This model combines separately measured means.
        No direct batch reuse sweep was performed.
        At N = 4, the model predicts a slight advantage
        for K = 1, whereas the measured single-use
        end-to-end result favors Naive.
        Do not interpret the crossover estimate as a
        measured break-even point.
      </p>
    </Section>
  )
}

function AesPerformance() {
  const [metric, setMetric] =
    useState<Metric>('latency')

  const isLatency = metric === 'latency'

  const unit = isLatency ? 'ns/op' : 'B/op'

  const rows = benchmarkResults.aes

  const chartData = rows.map((row) => ({
    label: row.operation === 'encrypt'
      ? 'Encryption'
      : 'Decryption',
    naive: isLatency
      ? row.naive.meanNs
      : row.naive.allocationBytes,
    dynamic: isLatency
      ? row.dynamic.meanNs
      : row.dynamic.allocationBytes,
    jca: isLatency
      ? row.jca.meanNs
      : row.jca.allocationBytes,
  }))

  return (
    <Section
      title="Experimental AES-128 Performance"
      description="Single-block encryption and decryption using initialized experimental AES implementations and a JCA reference."
    >
      <label className="block space-y-2">
        <span className="block text-sm text-muted">
          Measurement
        </span>

        <select
          className={selectClass}
          value={metric}
          onChange={(event) =>
            setMetric(event.target.value as Metric)
          }
        >
          <option value="latency">
            Execution time
          </option>
          <option value="allocation">
            Memory allocation
          </option>
        </select>
      </label>

      <p className="text-xs text-muted">
        {unit} · Lower is better
      </p>

      <ComparisonChart
        data={chartData}
        series={aesSeries}
        unit={unit}
      />

      <div className="overflow-x-auto">
        <table className="w-full text-left">
          <caption className="sr-only">
            Experimental AES benchmark measurements
          </caption>

          <thead
            className="border-y border-border
              text-muted"
          >
            <tr>
              {[
                'Operation',
                'Strategy',
                `Measurement (${unit})`,
              ].map((heading) => (
                <th
                  key={heading}
                  scope="col"
                  className={tableCellClass}
                >
                  {heading}
                </th>
              ))}
            </tr>
          </thead>

          <tbody className="divide-y divide-border">
            {rows.flatMap((row) =>
              (['naive', 'dynamic', 'jca'] as const).map(
                (strategy) => {
                  const result = row[strategy]

                  return (
                    <tr
                      key={`${row.operation}-${strategy}`}
                    >
                      <td
                        className={`${tableCellClass}
                          capitalize`}
                      >
                        {row.operation}
                      </td>

                      <td
                        className={`${tableCellClass}
                          uppercase`}
                      >
                        {strategy}
                      </td>

                      <td className={tableCellClass}>
                        {isLatency
                          ? `${format(result.meanNs)} ± ${format(result.errorNs)}`
                          : format(
                              result.allocationBytes,
                              2,
                            )}
                      </td>
                    </tr>
                  )
                },
              ),
            )}
          </tbody>
        </table>
      </div>

      <div className="grid gap-4 sm:grid-cols-2">
        {rows.map((row) => {
          const reduction =
            (
              1 -
              row.dynamic.meanNs / row.naive.meanNs
            ) * 100

          return (
            <SummaryCard
              key={row.operation}
              label={
                row.operation === 'encrypt'
                  ? 'Encryption time reduction'
                  : 'Decryption time reduction'
              }
              value={`${format(reduction, 2)}%`}
              description={
                row.operation === 'encrypt'
                  ? 'Overlapping JMH intervals'
                  : 'Separated reported JMH intervals'
              }
            />
          )
        })}
      </div>

      <p className="text-sm leading-relaxed text-muted">
        The experimental Dynamic AES implementation
        shows no clear encryption improvement in this
        experiment. Decryption has a modest mean time
        reduction, while Dynamic allocates more memory
        per block.
      </p>

      <div
        className="rounded-lg border border-border
          bg-background/40 p-4"
      >
        <h3 className="font-semibold">
          Research vs. Application Cryptography
        </h3>

        <p className="mt-2 text-sm leading-relaxed text-muted">
          JCA AES/ECB/NoPadding is used only as an
          initialized single-block benchmark reference.
          Hardware acceleration is a possible explanation
          for its performance, but was not independently
          verified.
        </p>

        <p className="mt-2 text-sm leading-relaxed text-muted">
          Experimental AES is research-only.
          CryptoFlow's application encryption API uses
          JCA AES-GCM, which is separate from these
          benchmark workloads.
        </p>
      </div>
    </Section>
  )
}

function BenchmarkMethodology() {
  const environment = [
    ['CPU', 'AMD Ryzen 7 8700G'],
    ['Operating system', 'Windows 11 Pro, build 26300'],
    ['JDK', 'Eclipse Temurin 21.0.13.1+2-LTS'],
    ['Benchmark framework', 'JMH 1.37'],
    ['Benchmark mode', 'AverageTime'],
    ['Threads', '1'],
    ['JVM forks', '2'],
    ['Warm-up', '3 × 1 second per fork'],
    ['Measurement', '5 × 1 second per fork'],
    ['Profiler', 'GC allocation metrics'],
    ['Matrix dimensions', '4, 16, 64, 256, 512'],
    ['Input vector pool', '256 vectors per dimension'],
    ['Random seed', '42 + matrix size'],
  ]

  return (
    <Section
      title="Benchmark Methodology"
      description="Reference environment, reproducibility details, and interpretation limits."
    >
      <dl className="divide-y divide-border">
        {environment.map(([label, value]) => (
          <div
            key={label}
            className="grid gap-1 py-3
              sm:grid-cols-2"
          >
            <dt className="text-sm text-muted">
              {label}
            </dt>

            <dd className="break-words text-sm">
              {value}
            </dd>
          </div>
        ))}
      </dl>

      <div className="space-y-3">
        <h3 className="font-semibold">
          Limitations
        </h3>

        <ul
          className="list-disc space-y-2 pl-5
            text-sm leading-relaxed text-muted"
        >
          <li>
            Results are specific to the tested Java
            implementations, hardware, and JVM.
          </li>

          <li>
            Matrix performance covers fixed circulant
            matrices, not all Toeplitz workloads.
          </li>

          <li>
            No comparison against every optimized
            structured-matrix algorithm was performed.
          </li>

          <li>
            Allocation metrics do not measure retained
            memory or peak heap usage.
          </li>

          <li>
            Observations within a JVM fork need not
            be independent.
          </li>

          <li>
            AES measurements exclude key preparation
            and do not measure AES-GCM throughput.
          </li>

          <li>
            Benchmark source changes were uncommitted
            when the original environment was captured.
            Exact source reproducibility is limited.
          </li>
        </ul>
      </div>

      <div className="space-y-3">
        <h3 className="font-semibold">
          Source Data &amp; Related Research
        </h3>

        <div className="flex flex-wrap gap-3">
          {[
            [
              'Benchmark report',
              'https://github.com/bagpiper1458/cryptoflow/blob/d9c6835/benchmarks/BENCHMARKS.md',
            ],
            [
              'Raw matrix results',
              'https://github.com/bagpiper1458/cryptoflow/blob/d9c6835/benchmarks/results/matrix-results.json',
            ],
            [
              'Raw AES results',
              'https://github.com/bagpiper1458/cryptoflow/blob/d9c6835/benchmarks/results/aes-results.json',
            ],
            [
              'Dynamic Matrix Multiplication',
              'https://github.com/bagpiper1458/dynamic-matrix-multiplication',
            ],
          ].map(([label, url]) => (
            <a
              key={url}
              href={url}
              target="_blank"
              rel="noopener noreferrer"
              className="rounded-lg border border-border
                px-4 py-2 text-sm text-primary
                hover:bg-surface-hover"
            >
              {label}
            </a>
          ))}
        </div>
      </div>
    </Section>
  )
}

export default function BenchmarkPage() {
  return (
    <main
      className="mx-auto w-full min-w-0 max-w-6xl
        space-y-8 px-4 py-8 sm:px-6 sm:py-12"
    >
      <ResearchOverview />
      <MatrixPerformance />
      <AmortizationAnalysis />
      <AesPerformance />
      <BenchmarkMethodology />
    </main>
  )
}