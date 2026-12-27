import { ChevronRight } from 'lucide-react'

import {
  Link,
  useLocation,
} from 'react-router'

const pageNames: Record<string, string> = {
  '/dashboard': 'Dashboard',
  '/encrypt': 'Encryption',
  '/decrypt': 'Decryption',
  '/history': 'Operation History',
  '/jobs': 'Matrix Jobs',
}

export default function Breadcrumbs() {
  const { pathname } = useLocation()

  const normalizedPath =
    pathname.replace(/\/+$/, '').toLowerCase()

  const pageName =
    pageNames[normalizedPath] ?? 'Page'

  return (
    <nav
      aria-label="Breadcrumb"
      className="flex items-center gap-2 text-sm"
    >
      <Link
        to="/dashboard"
        className="text-muted transition-colors
          hover:text-foreground"
      >
        {normalizedPath === '/jobs' ? 'Dashboard' : 'Workspace'}
      </Link>

      <ChevronRight
        aria-hidden="true"
        className="size-4 text-muted"
      />

      <span
        aria-current="page"
        className="font-medium text-foreground"
      >
        {pageName}
      </span>
    </nav>
  )
}
