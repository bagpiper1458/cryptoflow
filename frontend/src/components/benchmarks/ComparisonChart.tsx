import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'

interface ChartSeries {
  key: string
  name: string
  color: string
}

interface ComparisonChartProps {
  data: Record<string, string | number>[]
  series: ChartSeries[]
  unit: string
  xKey?: string
}

export default function ComparisonChart({
  data,
  series,
  unit,
  xKey = 'label',
}: ComparisonChartProps) {
  return (
    <div className="h-72 min-w-0 w-full sm:h-80">
      <ResponsiveContainer
        width="100%"
        height="100%"
      >
        <BarChart
          data={data}
          margin={{
            top: 12,
            right: 8,
            bottom: 8,
            left: 0,
          }}
        >
          <CartesianGrid
            stroke="#334155"
            strokeDasharray="3 3"
            vertical={false}
          />

          <XAxis
            dataKey={xKey}
            stroke="#94a3b8"
            tick={{ fontSize: 12 }}
            tickLine={false}
          />

          <YAxis
            width={65}
            stroke="#94a3b8"
            tick={{ fontSize: 11 }}
            tickLine={false}
            domain={[0, 'auto']}
            tickFormatter={(value) =>
              Number(value).toLocaleString('en-US', {
                notation: 'compact',
                maximumFractionDigits: 2,
              })
            }
          />

          <Tooltip
            contentStyle={{
              backgroundColor: '#1e293b',
              border: '1px solid #334155',
              borderRadius: '12px',
              color: '#f8fafc',
            }}
            labelStyle={{
              color: '#f8fafc',
              fontWeight: 600,
            }}
            cursor={{
              fill: '#334155',
              opacity: 0.3,
            }}
            formatter={(value) =>
              `${Number(value).toLocaleString('en-US', {
                maximumFractionDigits: 4,
              })} ${unit}`
            }
          />

          <Legend
            wrapperStyle={{
              fontSize: 12,
              paddingTop: 12,
            }}
          />

          {series.map((item) => (
            <Bar
              key={item.key}
              dataKey={item.key}
              name={item.name}
              fill={item.color}
              radius={[4, 4, 0, 0]}
              isAnimationActive={false}
            />
          ))}
        </BarChart>
      </ResponsiveContainer>
    </div>
  )
}