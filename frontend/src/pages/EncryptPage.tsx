import { LockKeyhole } from 'lucide-react'
import PagePlaceholder from '../components/PagePlaceholder'

export default function EncryptPage() {
  return (
    <PagePlaceholder
      title="Encryption"
      description="Encrypt your data using AES-128-GCM."
      icon={LockKeyhole}
    />
  )
}