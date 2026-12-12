import { Route, Routes } from 'react-router'

import AppLayout from '../layouts/AppLayout'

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
      <Route element={<AppLayout />}>
        <Route index element={<HomePage />} />

        <Route path="login" element={<LoginPage />} />
        <Route path="register" element={<RegisterPage />} />

        {/* Protected routes will be enforced in Step 4.4. */}
        <Route path="dashboard" element={<DashboardPage />} />
        <Route path="encrypt" element={<EncryptPage />} />
        <Route path="decrypt" element={<DecryptPage />} />
        <Route path="history" element={<HistoryPage />} />

        <Route path="benchmarks" element={<BenchmarksPage />} />

        <Route path="*" element={<NotFoundPage />} />
      </Route>
    </Routes>
  )
}