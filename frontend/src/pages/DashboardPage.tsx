import { LayoutDashboard } from 'lucide-react'
import PagePlaceholder from '../components/PagePlaceholder'

export default function DashboardPage() {
  return (
    <PagePlaceholder
      title="Dashboard"
      description="Overview of your account and cryptographic activity."
      icon={LayoutDashboard}
    />
  )
}