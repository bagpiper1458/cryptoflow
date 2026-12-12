import {
  LogOut,
  UserCircle,
} from 'lucide-react'

import { useNavigate } from 'react-router'

import { useAuth } from '../hooks/useAuth'
import Breadcrumbs from './Breadcrumbs'

export default function WorkspaceHeader() {
  const { user, signOut } = useAuth()

  const navigate = useNavigate()

  function handleLogout() {
    signOut()

    void navigate('/login', {
      replace: true,
    })
  }

  return (
    <header className="flex flex-wrap items-center
      justify-between gap-4 border-b border-border
      bg-surface px-4 py-4 sm:px-6 lg:px-8">

      <Breadcrumbs />

      <div className="flex min-w-0 items-center gap-4">
        <div className="flex min-w-0 items-center gap-2">
          <UserCircle
            className="size-8 shrink-0 text-primary"
          />

          <div className="min-w-0">
            <p className="max-w-32 truncate text-sm
              font-medium sm:max-w-40">
              {user?.username}
            </p>

            <p className="text-xs text-muted">
              Authenticated user
            </p>
          </div>
        </div>

        <button
          type="button"
          onClick={handleLogout}
          className="inline-flex shrink-0 items-center
            gap-2 rounded-lg border border-border
            px-3 py-2 text-sm font-medium
            text-muted transition-colors
            hover:border-danger/50 hover:bg-danger/10
            hover:text-danger"
        >
          <LogOut className="size-4" />
          Log out
        </button>
      </div>
    </header>
  )
}