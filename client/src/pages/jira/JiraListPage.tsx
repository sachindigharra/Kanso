import {
  Alert,
  Badge,
  Box,
  Button,
  CircularProgress,
  FormControlLabel,
  Link,
  MenuItem,
  Paper,
  Switch,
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
import { downloadFile, jiraApi, projectApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { PHASES, type Phase } from '../../api/types'
import { can } from '../../auth/permissions'
import { PageHeader, PhaseChip, PriorityChip, formatDate, label } from '../../components/ui'
import { useToast } from '../../components/Toast'
import { useAppSelector } from '../../store/store'
import { JiraFormDialog } from './JiraFormDialog'

export function JiraListPage() {
  const toast = useToast()
  const user = useAppSelector((s) => s.auth.user)
  const month = useAppSelector((s) => s.ui.month)
  const [text, setText] = useState('')
  const [phase, setPhase] = useState<Phase | ''>('')
  const [projectId, setProjectId] = useState('')
  const [mine, setMine] = useState(false)
  const [creating, setCreating] = useState(false)

  const projects = useQuery({ queryKey: ['projects'], queryFn: projectApi.list })
  const jiras = useQuery({
    queryKey: ['jiras', { month, phase, projectId, text, mine }],
    queryFn: () =>
      jiraApi.list({
        month: month || undefined,
        phase: phase || undefined,
        projectId: projectId ? Number(projectId) : undefined,
        q: text || undefined,
        mine: mine || undefined,
      }),
  })

  async function exportCsv() {
    try {
      await downloadFile(`/reports/jiras.csv${month ? `?month=${month}` : ''}`, 'kanso-jiras.csv')
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  return (
    <>
      <PageHeader
        title={month ? `Jira - ${month}` : 'Jira'}
        actions={
          <>
            <Button variant="outlined" onClick={exportCsv}>
              Export CSV
            </Button>
            {can.manage(user?.role) && (
              <Button variant="contained" onClick={() => setCreating(true)}>
                New Jira
              </Button>
            )}
          </>
        }
      />
      <Paper sx={{ p: 2, mb: 2, display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
        <TextField label="Search key or title" value={text} onChange={(e) => setText(e.target.value)} sx={{ maxWidth: 280 }} />
        <TextField select label="Phase" value={phase} onChange={(e) => setPhase(e.target.value as Phase | '')} sx={{ maxWidth: 200 }}>
          <MenuItem value="">All phases</MenuItem>
          {PHASES.map((p) => (
            <MenuItem key={p} value={p}>
              {label(p)}
            </MenuItem>
          ))}
        </TextField>
        <TextField select label="Project" value={projectId} onChange={(e) => setProjectId(e.target.value)} sx={{ maxWidth: 220 }}>
          <MenuItem value="">All projects</MenuItem>
          {(projects.data ?? []).map((p) => (
            <MenuItem key={p.id} value={p.id.toString()}>
              {p.name}
            </MenuItem>
          ))}
        </TextField>
        <FormControlLabel control={<Switch checked={mine} onChange={(e) => setMine(e.target.checked)} />} label="Assigned to me" />
      </Paper>

      {jiras.isLoading && <CircularProgress />}
      {jiras.error && <Alert severity="error">{errorMessage(jiras.error)}</Alert>}
      {jiras.data && (
        <TableContainer component={Paper}>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Jira</TableCell>
                <TableCell>Title</TableCell>
                <TableCell>Type</TableCell>
                <TableCell>Phase</TableCell>
                <TableCell>Priority</TableCell>
                <TableCell>BA</TableCell>
                <TableCell>Developer</TableCell>
                <TableCell>Tester</TableCell>
                <TableCell>Due</TableCell>
                <TableCell align="center">Open points</TableCell>
                <TableCell align="center">Blockers</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {jiras.data.map((j) => (
                <TableRow key={j.id} hover>
                  <TableCell>
                    <Link component={RouterLink} to={`/jiras/${j.id}`} underline="hover" sx={{ fontWeight: 600 }}>
                      {j.jiraKey}
                    </Link>
                    {j.carryForwardCount > 0 && (
                      <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                        carried x{j.carryForwardCount}
                      </Typography>
                    )}
                  </TableCell>
                  <TableCell sx={{ maxWidth: 320 }}>{j.title}</TableCell>
                  <TableCell>{label(j.type)}</TableCell>
                  <TableCell>
                    <PhaseChip phase={j.phase} />
                  </TableCell>
                  <TableCell>
                    <PriorityChip priority={j.priority} />
                  </TableCell>
                  <TableCell>{j.assignedBa?.name ?? '-'}</TableCell>
                  <TableCell>{j.assignedDeveloper?.name ?? '-'}</TableCell>
                  <TableCell>{j.assignedTester?.name ?? '-'}</TableCell>
                  <TableCell sx={{ color: j.overdue ? 'error.main' : undefined, fontWeight: j.overdue ? 600 : undefined }}>
                    {formatDate(j.dueDate)}
                  </TableCell>
                  <TableCell align="center">
                    <Badge badgeContent={j.openPoints} color="info" showZero={false}>
                      <Box sx={{ width: 8 }} />
                    </Badge>
                    {j.openPoints === 0 && '-'}
                  </TableCell>
                  <TableCell align="center">
                    <Badge badgeContent={j.openBlockers} color="error" showZero={false}>
                      <Box sx={{ width: 8 }} />
                    </Badge>
                    {j.openBlockers === 0 && '-'}
                  </TableCell>
                </TableRow>
              ))}
              {jiras.data.length === 0 && (
                <TableRow>
                  <TableCell colSpan={11}>
                    <Typography color="text.secondary">No Jira match the current filters.</Typography>
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </TableContainer>
      )}
      <JiraFormDialog open={creating} onClose={() => setCreating(false)} defaultMonth={month} />
    </>
  )
}
