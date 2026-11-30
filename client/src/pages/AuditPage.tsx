import {
  Alert,
  Button,
  CircularProgress,
  Link,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { adminApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { PageHeader, formatDateTime, label } from '../components/ui'
import { useToast } from '../components/Toast'

export function AuditPage() {
  const toast = useToast()
  const [filter, setFilter] = useState('')
  const { data, isLoading, error, refetch } = useQuery({ queryKey: ['audit'], queryFn: () => adminApi.audit(500) })

  async function runEscalations() {
    try {
      const r = await adminApi.runEscalations()
      toast(
        `Escalations: ${r.openPointEscalations} open points, ${r.deadlineAlerts} deadlines, ${r.missingDocumentAlerts} missing documents`,
      )
      void refetch()
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  const rows = (data ?? []).filter((a) =>
    `${a.jiraKey ?? ''} ${a.userName ?? ''} ${a.action} ${a.field ?? ''}`.toLowerCase().includes(filter.toLowerCase()),
  )

  return (
    <>
      <PageHeader
        title="Audit log"
        actions={
          <>
            <TextField label="Filter" value={filter} onChange={(e) => setFilter(e.target.value)} sx={{ width: 220 }} />
            <Button variant="outlined" onClick={runEscalations}>
              Run escalation check
            </Button>
          </>
        }
      />
      {isLoading && <CircularProgress />}
      {error && <Alert severity="error">{errorMessage(error)}</Alert>}
      {data && (
        <TableContainer component={Paper}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>When</TableCell>
                <TableCell>Who</TableCell>
                <TableCell>Jira</TableCell>
                <TableCell>Action</TableCell>
                <TableCell>Field</TableCell>
                <TableCell>Old value</TableCell>
                <TableCell>New value</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {rows.map((a) => (
                <TableRow key={a.id} hover>
                  <TableCell>{formatDateTime(a.createdAt)}</TableCell>
                  <TableCell>{a.userName}</TableCell>
                  <TableCell>
                    {a.jiraId ? (
                      <Link component={RouterLink} to={`/jiras/${a.jiraId}`}>
                        {a.jiraKey}
                      </Link>
                    ) : (
                      '-'
                    )}
                  </TableCell>
                  <TableCell>{label(a.action)}</TableCell>
                  <TableCell>{a.field ?? '-'}</TableCell>
                  <TableCell>{a.oldValue ?? '-'}</TableCell>
                  <TableCell>{a.newValue ?? '-'}</TableCell>
                </TableRow>
              ))}
              {rows.length === 0 && (
                <TableRow>
                  <TableCell colSpan={7}>
                    <Typography color="text.secondary">No entries.</Typography>
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </TableContainer>
      )}
    </>
  )
}
