import { lazy, Suspense } from 'react'
import type { ReactNode } from 'react'
import { Route, Routes } from 'react-router'

import PublicLayout from '../layouts/PublicLayout'
import WorkspaceLayout from '../layouts/WorkspaceLayout'

import ProtectedRoute from './ProtectedRoute'
import PageLoading from '../components/PageLoading'

// Eagerly loaded pages.
import HomePage from '../pages/HomePage'
import NotFoundPage from '../pages/NotFoundPage'

// Public pages loaded on demand.
const LoginPage = lazy(() => import('../pages/LoginPage'))

const RegisterPage = lazy(
  () => import('../pages/RegisterPage')
)

const BenchmarksPage = lazy(
  () => import('../pages/BenchmarksPage')
)

// Authenticated pages loaded on demand.
const DashboardPage = lazy(
  () => import('../pages/DashboardPage')
)

const EncryptPage = lazy(
  () => import('../pages/EncryptPage')
)

const DecryptPage = lazy(
  () => import('../pages/DecryptPage')
)

const HistoryPage = lazy(
  () => import('../pages/HistoryPage')
)

const JobsPage = lazy(() => import('../pages/JobsPage'))

function withPageLoading(page: ReactNode) {
  return (
    <Suspense fallback={<PageLoading />}>
      {page}
    </Suspense>
  )
}

export default function AppRoutes() {
  return (
    <Routes>
      {/* Public routes */}
      <Route element={<PublicLayout />}>
        <Route index element={<HomePage />} />

        <Route
          path="login"
          element={withPageLoading(<LoginPage />)}
        />

        <Route
          path="register"
          element={withPageLoading(<RegisterPage />)}
        />

        <Route
          path="benchmarks"
          element={withPageLoading(<BenchmarksPage />)}
        />

        <Route path="*" element={<NotFoundPage />} />
      </Route>

      {/* Authenticated workspace */}
      <Route element={<ProtectedRoute />}>
        <Route element={<WorkspaceLayout />}>
          <Route
            path="dashboard"
            element={withPageLoading(<DashboardPage />)}
          />

          <Route
            path="encrypt"
            element={withPageLoading(<EncryptPage />)}
          />

          <Route
            path="decrypt"
            element={withPageLoading(<DecryptPage />)}
          />

          <Route
            path="history"
            element={withPageLoading(<HistoryPage />)}
          />

          <Route
            path="jobs"
            element={withPageLoading(<JobsPage />)}
          />
        </Route>
      </Route>
    </Routes>
  )
}
