import { UnlockKeyhole } from 'lucide-react'
import PagePlaceholder from '../components/PagePlaceholder'

export default function DecryptPage() {
  return (
    <PagePlaceholder
      title="Decryption"
      description="Decrypt and authenticate encrypted payloads."
      icon={UnlockKeyhole}
    />
  )
}