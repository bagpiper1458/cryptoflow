import { BarChart3 } from 'lucide-react'
import PagePlaceholder from '../components/PagePlaceholder'

export default function BenchmarksPage() {
  return (
    <PagePlaceholder
      title="Performance Benchmarks"
      description="Explore Dynamic Multiplication and experimental AES-128 performance."
      icon={BarChart3}
    />
  )
}