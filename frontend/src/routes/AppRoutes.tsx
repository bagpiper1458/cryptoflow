import { Route, Routes } from 'react-router'

import PublicLayout from '../layouts/PublicLayout'
import WorkspaceLayout from '../layouts/WorkspaceLayout'

import ProtectedRoute from './ProtectedRoute'

import HomePage from '../pages/HomePage'
import LoginPage from '../pages/LoginPage'
import RegisterPage from '../pages/RegisterPage'
import DashboardPage from '../pages/DashboardPage'
import EncryptPage from '../pages/EncryptPage'
import DecryptPage from '../pages/DecryptPage'
import HistoryPage from '../pages/HistoryPage'
import BenchmarksPage from '../pages/BenchmarksPage'
import NotFoundPage from '../pages/NotFoundPage'

export default function AppRoutes() {
  return (
    <Routes>
      {/* Public routes */}
      <Route element={<PublicLayout />}>
        <Route index element={<HomePage />} />

        <Route path="login" element={<LoginPage />} />

        <Route
          path="register"
          element={<RegisterPage />}
        />

        <Route
          path="benchmarks"
          element={<BenchmarksPage />}
        />

        <Route path="*" element={<NotFoundPage />} />
      </Route>

      {/* Authenticated workspace */}
      <Route element={<ProtectedRoute />}>
        <Route element={<WorkspaceLayout />}>
          <Route
            path="dashboard"
            element={<DashboardPage />}
          />

          <Route
            path="encrypt"
            element={<EncryptPage />}
          />

          <Route
            path="decrypt"
            element={<DecryptPage />}
          />

          <Route
            path="history"
            element={<HistoryPage />}
          />
        </Route>
      </Route>
    </Routes>
  )
}