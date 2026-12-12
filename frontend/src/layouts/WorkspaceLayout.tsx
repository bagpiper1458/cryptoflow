import { Outlet } from 'react-router'

import WorkspaceSidebar from '../components/WorkspaceSidebar'
import WorkspaceHeader from '../components/WorkspaceHeader'

export default function WorkspaceLayout() {
  return (
    <div className="flex min-h-screen flex-col
      lg:flex-row">

      <WorkspaceSidebar />

      <div className="flex min-w-0 flex-1 flex-col">
        <WorkspaceHeader />

        <main className="mx-auto w-full max-w-7xl
          flex-1 px-4 py-6 sm:px-6 lg:p-8">

          <Outlet />

        </main>

        <footer className="border-t border-border
          px-6 py-4 text-center text-xs text-muted">
          CryptoFlow · Secure Processing & Performance Analysis
        </footer>
      </div>
    </div>
  )
}