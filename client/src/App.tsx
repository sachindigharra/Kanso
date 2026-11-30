import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import { ProtectedRoute } from './auth/ProtectedRoute'
import { Layout } from './components/Layout'
import { AuditPage } from './pages/AuditPage'
import { DashboardPage } from './pages/DashboardPage'
import { ImportPage } from './pages/ImportPage'
import { JiraDetailPage } from './pages/jira/JiraDetailPage'
import { JiraListPage } from './pages/jira/JiraListPage'
import { LoginPage } from './pages/LoginPage'
import { MonthTransitionPage } from './pages/MonthTransitionPage'
import { NotificationsPage } from './pages/NotificationsPage'
import { PerformancePage } from './pages/PerformancePage'
import { RegisterPage } from './pages/RegisterPage'
import { ReportsPage } from './pages/reports/ReportsPage'
import { TeamPage } from './pages/TeamPage'

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/register" element={<RegisterPage />} />
        <Route element={<ProtectedRoute />}>
          <Route element={<Layout />}>
            <Route index element={<DashboardPage />} />
            <Route path="jiras" element={<JiraListPage />} />
            <Route path="jiras/:id" element={<JiraDetailPage />} />
            <Route path="performance" element={<PerformancePage />} />
            <Route path="reports" element={<Navigate to="/reports/daily" replace />} />
            <Route path="reports/:view" element={<ReportsPage />} />
            <Route path="notifications" element={<NotificationsPage />} />
            <Route element={<ProtectedRoute roles={['ADMIN']} />}>
              <Route path="import" element={<ImportPage />} />
              <Route path="months" element={<MonthTransitionPage />} />
              <Route path="team" element={<TeamPage />} />
              <Route path="audit" element={<AuditPage />} />
            </Route>
          </Route>
        </Route>
        <Route path="*" element={<Navigate to="/" replace />} />
      </Routes>
    </BrowserRouter>
  )
}
