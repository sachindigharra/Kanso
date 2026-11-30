import {
  Alert,
  Box,
  Button,
  Chip,
  FormControlLabel,
  InputAdornment,
  Link,
  MenuItem,
  Paper,
  Switch,
  Table,
  TableCell,
  TableContainer,
  TableHead,
  TablePagination,
  TableRow,
  TableSortLabel,
  TableBody,
  TextField,
  Typography,
  alpha,
} from '@mui/material'
import AddRounded from '@mui/icons-material/AddRounded'
import FileDownloadOutlined from '@mui/icons-material/FileDownloadOutlined'
import SearchRounded from '@mui/icons-material/SearchRounded'
import UploadFileOutlined from '@mui/icons-material/UploadFileOutlined'
import ViewKanbanOutlined from '@mui/icons-material/ViewKanbanOutlined'
import { useQuery } from '@tanstack/react-query'
import { useMemo, useState } from 'react'
import { Link as RouterLink, useNavigate } from 'react-router-dom'
import { downloadFile, jiraApi, projectApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { PHASES, PRIORITIES, type Jira, type Phase } from '../../api/types'
import { can } from '../../auth/permissions'
import { useToast } from '../../components/Toast'
import {
  EmptyState,
  PageHeader,
  PhaseChip,
  PriorityChip,
  ProgressBar,
  SoftChip,
  StatusChip,
  TableSkeleton,
  UserAvatar,
  formatDate,
  label,
} from '../../components/ui'
import { PHASE_COLORS, stla } from '../../design/colors'
import { useAppSelector } from '../../store/store'
import { daysSince, monthLabel, formatShortDate } from '../../utils/dates'
import { JiraFormDialog } from './JiraFormDialog'

type SortKey = 'jiraKey' | 'phase' | 'priority' | 'progress' | 'due' | 'update'
type Direction = 'asc' | 'desc'

function compare(a: Jira, b: Jira, key: SortKey): number {
  switch (key) {
    case 'jiraKey':
      return a.jiraKey.localeCompare(b.jiraKey, undefined, { numeric: true })
    case 'phase':
      return PHASES.indexOf(a.phase) - PHASES.indexOf(b.phase)
    case 'priority':
      return PRIORITIES.indexOf(a.priority) - PRIORITIES.indexOf(b.priority)
    case 'progress':
      return a.progressPercent - b.progressPercent
    case 'due':
      return (a.dueDate ?? '9999').localeCompare(b.dueDate ?? '9999')
    case 'update':
      return (a.latestUpdate?.date ?? '').localeCompare(b.latestUpdate?.date ?? '')
  }
}

const clamp = (lines: number) => ({
  display: '-webkit-box',
  WebkitLineClamp: lines,
  WebkitBoxOrient: 'vertical' as const,
  overflow: 'hidden',
})

export function JiraListPage() {
  const toast = useToast()
  const navigate = useNavigate()
  const user = useAppSelector((s) => s.auth.user)
  const month = useAppSelector((s) => s.ui.month)
  const [text, setText] = useState('')
  const [phase, setPhase] = useState<Phase | ''>('')
  const [projectId, setProjectId] = useState('')
  const [mine, setMine] = useState(false)
  const [creating, setCreating] = useState(false)
  const [sort, setSort] = useState<{ key: SortKey; dir: Direction }>({ key: 'jiraKey', dir: 'asc' })
  const [page, setPage] = useState(0)
  const [rowsPerPage, setRowsPerPage] = useState(25)

  const projects = useQuery({ queryKey: ['projects'], queryFn: projectApi.list })
  const jiras = useQuery({
    queryKey: ['jiras', { month, projectId, text, mine }],
    queryFn: () =>
      jiraApi.list({
        month: month || undefined,
        projectId: projectId ? Number(projectId) : undefined,
        q: text || undefined,
        mine: mine || undefined,
      }),
  })

  const all = jiras.data
  const counts = useMemo(() => {
    const result: Partial<Record<Phase, number>> = {}
    all?.forEach((j) => {
      result[j.phase] = (result[j.phase] ?? 0) + 1
    })
    return result
  }, [all])

  const rows = useMemo(() => {
    const filtered = (all ?? []).filter((j) => !phase || j.phase === phase)
    const sorted = [...filtered].sort((a, b) => compare(a, b, sort.key))
    return sort.dir === 'asc' ? sorted : sorted.reverse()
  }, [all, phase, sort])
  const visible = rows.slice(page * rowsPerPage, page * rowsPerPage + rowsPerPage)

  const sortBy = (key: SortKey) => {
    setSort((s) => (s.key === key ? { key, dir: s.dir === 'asc' ? 'desc' : 'asc' } : { key, dir: 'asc' }))
    setPage(0)
  }
  const header = (key: SortKey, title: string) => (
    <TableSortLabel active={sort.key === key} direction={sort.key === key ? sort.dir : 'asc'} onClick={() => sortBy(key)}>
      {title}
    </TableSortLabel>
  )

  async function exportCsv() {
    try {
      await downloadFile(`/reports/jiras.csv${month ? `?month=${month}` : ''}`, 'kanso-jiras.csv')
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  const admin = can.manage(user?.role)

  return (
    <>
      <PageHeader
        title="Jira tracker"
        subtitle={`${month ? monthLabel(month) : 'All months'} - ${all?.length ?? 0} Jira. Progress, owners, latest updates and blockers in one place.`}
        actions={
          <>
            <Button variant="outlined" startIcon={<FileDownloadOutlined />} onClick={exportCsv}>
              Export CSV
            </Button>
            {admin && (
              <>
                <Button variant="outlined" startIcon={<UploadFileOutlined />} component={RouterLink} to="/import">
                  Import
                </Button>
                <Button variant="contained" startIcon={<AddRounded />} onClick={() => setCreating(true)}>
                  New Jira
                </Button>
              </>
            )}
          </>
        }
      />

      <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', mb: 2 }}>
        <Chip
          label={`All ${all?.length ?? 0}`}
          onClick={() => {
            setPhase('')
            setPage(0)
          }}
          color={phase === '' ? 'primary' : 'default'}
          variant={phase === '' ? 'filled' : 'outlined'}
        />
        {PHASES.map((p) => (
          <Chip
            key={p}
            label={`${label(p)} ${counts[p] ?? 0}`}
            onClick={() => {
              setPhase(phase === p ? '' : p)
              setPage(0)
            }}
            variant={phase === p ? 'filled' : 'outlined'}
            sx={
              phase === p
                ? { bgcolor: PHASE_COLORS[p], color: p === 'TESTING' ? stla.anthracite : stla.white, '&:hover': { bgcolor: PHASE_COLORS[p] } }
                : { borderColor: alpha(PHASE_COLORS[p], 0.6) }
            }
          />
        ))}
      </Box>

      <Paper sx={{ p: 2, mb: 2, display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
        <TextField
          label="Search key or title"
          value={text}
          onChange={(e) => {
            setText(e.target.value)
            setPage(0)
          }}
          sx={{ maxWidth: 320 }}
          slotProps={{
            input: {
              startAdornment: (
                <InputAdornment position="start">
                  <SearchRounded fontSize="small" />
                </InputAdornment>
              ),
            },
          }}
        />
        <TextField select label="Project" value={projectId} onChange={(e) => setProjectId(e.target.value)} sx={{ maxWidth: 240 }}>
          <MenuItem value="">All projects</MenuItem>
          {(projects.data ?? []).map((p) => (
            <MenuItem key={p.id} value={p.id.toString()}>
              {p.name}
            </MenuItem>
          ))}
        </TextField>
        <FormControlLabel control={<Switch checked={mine} onChange={(e) => setMine(e.target.checked)} />} label="Assigned to me" />
      </Paper>

      {jiras.error && <Alert severity="error">{errorMessage(jiras.error)}</Alert>}
      <Paper sx={{ overflow: 'hidden' }}>
        <TableContainer sx={{ maxHeight: 'calc(100vh - 330px)', minHeight: 200 }}>
          <Table size="small" stickyHeader sx={{ minWidth: 1500 }}>
            <TableHead>
              <TableRow>
                <TableCell sx={{ position: 'sticky', left: 0, zIndex: 3, minWidth: 280 }}>{header('jiraKey', 'Jira')}</TableCell>
                <TableCell>{header('phase', 'Phase')}</TableCell>
                <TableCell sx={{ minWidth: 150 }}>{header('progress', 'Progress')}</TableCell>
                <TableCell>Team</TableCell>
                <TableCell sx={{ minWidth: 280 }}>{header('update', 'Latest update')}</TableCell>
                <TableCell sx={{ minWidth: 200 }}>Next steps</TableCell>
                <TableCell>Blockers</TableCell>
                <TableCell>Testing</TableCell>
                <TableCell>Validation</TableCell>
                <TableCell>{header('priority', 'Priority')}</TableCell>
                <TableCell>{header('due', 'Due')}</TableCell>
              </TableRow>
            </TableHead>
            {jiras.isLoading ? (
              <TableSkeleton columns={11} />
            ) : (
              <TableBody>
                {visible.map((j) => {
                  const update = j.latestUpdate
                  const summary = update?.completed ?? update?.statusNote ?? update?.comments
                  const finished = j.phase === 'DEPLOYED' || j.phase === 'CLOSED'
                  const stale = !finished && update && daysSince(update.date) >= 3
                  return (
                    <TableRow key={j.id} hover sx={{ cursor: 'pointer' }} onClick={() => navigate(`/jiras/${j.id}`)}>
                      <TableCell sx={{ position: 'sticky', left: 0, zIndex: 1, bgcolor: 'background.paper' }}>
                        <Link
                          component={RouterLink}
                          to={`/jiras/${j.id}`}
                          underline="hover"
                          sx={{ fontWeight: 700 }}
                          onClick={(e) => e.stopPropagation()}
                        >
                          {j.jiraKey}
                        </Link>
                        <Typography variant="body2" sx={clamp(2)}>
                          {j.title}
                        </Typography>
                        <Typography variant="caption" color="text.secondary">
                          {label(j.type)}
                          {j.carryForwardCount > 0 ? ` - carried x${j.carryForwardCount}` : ''}
                        </Typography>
                      </TableCell>
                      <TableCell>
                        <PhaseChip phase={j.phase} />
                      </TableCell>
                      <TableCell>
                        <ProgressBar value={j.progressPercent} />
                      </TableCell>
                      <TableCell>
                        <Box sx={{ display: 'flex', gap: 0.5 }}>
                          <UserAvatar name={j.assignedBa?.name} size={26} title={`Business analyst: ${j.assignedBa?.name ?? 'unassigned'}`} />
                          <UserAvatar name={j.assignedDeveloper?.name} size={26} title={`Developer: ${j.assignedDeveloper?.name ?? 'unassigned'}`} />
                          <UserAvatar name={j.assignedTester?.name} size={26} title={`Tester: ${j.assignedTester?.name ?? 'unassigned'}`} />
                        </Box>
                      </TableCell>
                      <TableCell>
                        {update ? (
                          <>
                            <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75, mb: 0.25 }}>
                              <Typography variant="caption" color="text.secondary">
                                {formatShortDate(update.date)} - {update.author}
                              </Typography>
                              {stale && <SoftChip text={`${daysSince(update.date)}d old`} color={stla.orange} />}
                            </Box>
                            <Typography variant="body2" sx={clamp(2)}>
                              {summary ?? '-'}
                            </Typography>
                          </>
                        ) : (
                          <Typography variant="body2" color="text.secondary">
                            No updates yet
                          </Typography>
                        )}
                      </TableCell>
                      <TableCell>
                        <Typography variant="body2" sx={clamp(2)}>
                          {update?.nextSteps ?? '-'}
                        </Typography>
                      </TableCell>
                      <TableCell>
                        {j.openBlockers > 0 ? (
                          <SoftChip text={`${j.openBlockers} blocker${j.openBlockers > 1 ? 's' : ''}`} color={stla.tangerine} dot />
                        ) : update?.blockers ? (
                          <Typography variant="body2" sx={{ ...clamp(2), color: 'error.main' }}>
                            {update.blockers}
                          </Typography>
                        ) : (
                          <Typography variant="body2" color="text.secondary">
                            -
                          </Typography>
                        )}
                      </TableCell>
                      <TableCell>
                        <StatusChip status={j.testCaseStatus} />
                      </TableCell>
                      <TableCell>
                        <StatusChip status={j.businessValidationStatus} />
                      </TableCell>
                      <TableCell>
                        <PriorityChip priority={j.priority} />
                      </TableCell>
                      <TableCell sx={{ whiteSpace: 'nowrap', color: j.overdue ? 'error.main' : undefined, fontWeight: j.overdue ? 700 : undefined }}>
                        {formatDate(j.dueDate)}
                      </TableCell>
                    </TableRow>
                  )
                })}
              </TableBody>
            )}
          </Table>
          {!jiras.isLoading && rows.length === 0 && (
            <EmptyState
              icon={<ViewKanbanOutlined />}
              title="No Jira match these filters"
              description={
                admin
                  ? 'Clear the filters, create a Jira, or import your Excel or CSV tracker to get started.'
                  : 'Clear the filters or pick another month.'
              }
              action={
                admin ? (
                  <Button variant="contained" component={RouterLink} to="/import" startIcon={<UploadFileOutlined />}>
                    Import from Excel / CSV
                  </Button>
                ) : undefined
              }
            />
          )}
        </TableContainer>
        <TablePagination
          component="div"
          count={rows.length}
          page={page}
          onPageChange={(_, p) => setPage(p)}
          rowsPerPage={rowsPerPage}
          onRowsPerPageChange={(e) => {
            setRowsPerPage(Number(e.target.value))
            setPage(0)
          }}
          rowsPerPageOptions={[10, 25, 50, 100]}
        />
      </Paper>
      <JiraFormDialog open={creating} onClose={() => setCreating(false)} defaultMonth={month} />
    </>
  )
}
