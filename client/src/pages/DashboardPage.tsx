import { Alert, Box, CircularProgress, Grid, Paper, Typography } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { dashboardApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { PageHeader, StatCard, label } from '../components/ui'
import { useAppSelector } from '../store/store'

export function DashboardPage() {
  const month = useAppSelector((s) => s.ui.month)
  const { data, isLoading, error } = useQuery({
    queryKey: ['dashboard', 'project', month],
    queryFn: () => dashboardApi.project(month || undefined),
  })

  if (isLoading) return <CircularProgress />
  if (error || !data) return <Alert severity="error">{errorMessage(error)}</Alert>

  const phases = Object.entries(data.phaseDistribution).map(([phase, count]) => ({ phase: label(phase), count }))

  return (
    <>
      <PageHeader title={month ? `Project dashboard - ${month}` : 'Project dashboard'} />
      <Grid container spacing={2} sx={{ mb: 3 }}>
        <Grid size={{ xs: 6, md: 2.4 }}>
          <StatCard title="Total Jira" value={data.total} />
        </Grid>
        <Grid size={{ xs: 6, md: 2.4 }}>
          <StatCard title="Completed" value={data.completed} color="#2e7d32" />
        </Grid>
        <Grid size={{ xs: 6, md: 2.4 }}>
          <StatCard title="In progress" value={data.inProgress} color="#2d4ea2" />
        </Grid>
        <Grid size={{ xs: 6, md: 2.4 }}>
          <StatCard title="Blocked" value={data.blocked} color="#ed6c02" />
        </Grid>
        <Grid size={{ xs: 6, md: 2.4 }}>
          <StatCard title="Overdue" value={data.overdue} color="#d32f2f" />
        </Grid>
      </Grid>
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, lg: 6 }}>
          <Paper sx={{ p: 2 }}>
            <Typography variant="h6" gutterBottom>
              Phase distribution
            </Typography>
            <Box sx={{ height: 300 }}>
              <ResponsiveContainer>
                <BarChart data={phases}>
                  <CartesianGrid strokeDasharray="3 3" />
                  <XAxis dataKey="phase" tick={{ fontSize: 11 }} interval={0} />
                  <YAxis allowDecimals={false} />
                  <Tooltip />
                  <Bar dataKey="count" name="Jira" fill="#2d4ea2" />
                </BarChart>
              </ResponsiveContainer>
            </Box>
          </Paper>
        </Grid>
        <Grid size={{ xs: 12, lg: 6 }}>
          <Paper sx={{ p: 2 }}>
            <Typography variant="h6" gutterBottom>
              Monthly trend
            </Typography>
            <Box sx={{ height: 300 }}>
              <ResponsiveContainer>
                <BarChart data={data.monthlyTrend}>
                  <CartesianGrid strokeDasharray="3 3" />
                  <XAxis dataKey="month" />
                  <YAxis allowDecimals={false} />
                  <Tooltip />
                  <Legend />
                  <Bar dataKey="created" name="Created" fill="#2d4ea2" />
                  <Bar dataKey="closed" name="Closed" fill="#2e7d32" />
                  <Bar dataKey="delayed" name="Delayed" fill="#d32f2f" />
                </BarChart>
              </ResponsiveContainer>
            </Box>
          </Paper>
        </Grid>
      </Grid>
    </>
  )
}
