import { LogIn } from 'lucide-react'
import PagePlaceholder from '../components/PagePlaceholder'

export default function LoginPage() {
  return (
    <PagePlaceholder
      title="Log in"
      description="Access your CryptoFlow account."
      icon={LogIn}
    />
  )
}