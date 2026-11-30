import {
  Alert,
  CircularProgress,
  Paper,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Tabs,
  Typography,
} from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { dashboardApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { PageHeader } from '../components/ui'
import { useAppSelector } from '../store/store'

interface Column<T> {
  header: string
  cell: (row: T) => ReactNode
  numeric?: boolean
}

function StatsTable<T extends { userId: number }>({
  rows,
  columns,
  note,
}: {
  rows: T[]
  columns: Column<T>[]
  note: string
}) {
  return (
    <>
      <Typography variant="body2" color="text.secondary" sx={{ mb: 1 }}>
        {note}
      </Typography>
      <TableContainer component={Paper}>
        <Table size="small">
          <TableHead>
            <TableRow>
              {columns.map((c) => (
                <TableCell key={c.header} align={c.numeric ? 'right' : 'left'}>
                  {c.header}
                </TableCell>
              ))}
            </TableRow>
          </TableHead>
          <TableBody>
            {rows.map((row) => (
              <TableRow key={row.userId} hover>
                {columns.map((c) => (
                  <TableCell key={c.header} align={c.numeric ? 'right' : 'left'}>
                    {c.cell(row)}
                  </TableCell>
                ))}
              </TableRow>
            ))}
            {rows.length === 0 && (
              <TableRow>
                <TableCell colSpan={columns.length}>No team members with this role yet.</TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
    </>
  )
}

export function PerformancePage() {
  const month = useAppSelector((s) => s.ui.month)
  const [tab, setTab] = useState(0)
  const m = month || undefined

  const ba = useQuery({ queryKey: ['perf', 'ba', month], queryFn: () => dashboardApi.businessAnalysts(m) })
  const dev = useQuery({ queryKey: ['perf', 'dev', month], queryFn: () => dashboardApi.developers(m) })
  const tester = useQuery({ queryKey: ['perf', 'tester', month], queryFn: () => dashboardApi.testers(m) })
  const active = [ba, dev, tester][tab]

  return (
    <>
      <PageHeader title={month ? `Team performance - ${month}` : 'Team performance'} />
      <Tabs value={tab} onChange={(_, v: number) => setTab(v)} sx={{ mb: 2 }}>
        <Tab label="Business analysts" />
        <Tab label="Developers" />
        <Tab label="Testers" />
      </Tabs>
      {active.isLoading && <CircularProgress />}
      {active.error && <Alert severity="error">{errorMessage(active.error)}</Alert>}
      {tab === 0 && ba.data && (
        <StatsTable
          note="Efficiency = completed Jira / assigned Jira. Design time is measured from Jira creation to the actual design date."
          rows={ba.data}
          columns={[
            { header: 'Business analyst', cell: (r) => r.name },
            { header: 'Assigned', cell: (r) => r.assigned, numeric: true },
            { header: 'Completed', cell: (r) => r.completed, numeric: true },
            { header: 'Avg design days', cell: (r) => r.avgDesignDays, numeric: true },
            { header: 'Open points / Jira', cell: (r) => r.openPointsPerJira, numeric: true },
            { header: 'FSD revisions', cell: (r) => r.fsdRevisions, numeric: true },
            { header: 'Delayed designs', cell: (r) => r.delayedDesigns, numeric: true },
            { header: 'Efficiency %', cell: (r) => r.efficiency, numeric: true },
          ]}
        />
      )}
      {tab === 1 && dev.data && (
        <StatsTable
          note="Performance = completed story points / assigned story points."
          rows={dev.data}
          columns={[
            { header: 'Developer', cell: (r) => r.name },
            { header: 'Assigned', cell: (r) => r.assigned, numeric: true },
            { header: 'Completed', cell: (r) => r.completed, numeric: true },
            { header: 'Avg dev days', cell: (r) => r.avgDevelopmentDays, numeric: true },
            { header: 'Reopened', cell: (r) => r.reopened, numeric: true },
            { header: 'Review rejections', cell: (r) => r.codeReviewRejections, numeric: true },
            { header: 'Blocked', cell: (r) => r.blocked, numeric: true },
            { header: 'Points done / assigned', cell: (r) => `${r.completedStoryPoints} / ${r.assignedStoryPoints}`, numeric: true },
            { header: 'Logged hours', cell: (r) => r.loggedHours, numeric: true },
            { header: 'Performance %', cell: (r) => r.performance, numeric: true },
          ]}
        />
      )}
      {tab === 2 && tester.data && (
        <StatsTable
          note="Test coverage is the average test completion % of Jira that have started testing."
          rows={tester.data}
          columns={[
            { header: 'Tester', cell: (r) => r.name },
            { header: 'Assigned', cell: (r) => r.assigned, numeric: true },
            { header: 'Jira tested', cell: (r) => r.tested, numeric: true },
            { header: 'Defects', cell: (r) => r.defects, numeric: true },
            { header: 'UAT defects', cell: (r) => r.uatDefects, numeric: true },
            { header: 'Production defects', cell: (r) => r.productionDefects, numeric: true },
            { header: 'Test coverage %', cell: (r) => r.testCoverage, numeric: true },
            { header: 'Execution hours', cell: (r) => r.executionHours, numeric: true },
          ]}
        />
      )}
    </>
  )
}
