import { History } from 'lucide-react'
import PagePlaceholder from '../components/PagePlaceholder'

export default function HistoryPage() {
  return (
    <PagePlaceholder
      title="Operation History"
      description="Review your personal encryption and decryption records."
      icon={History}
    />
  )
}