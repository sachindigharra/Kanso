import {
  Alert,
  Box,
  Button,
  Chip,
  Grid,
  List,
  ListItemButton,
  ListItemText,
  Skeleton,
  Typography,
  useTheme,
} from '@mui/material'
import AutorenewRounded from '@mui/icons-material/AutorenewRounded'
import BlockOutlined from '@mui/icons-material/BlockOutlined'
import EditNoteOutlined from '@mui/icons-material/EditNoteOutlined'
import HourglassEmptyOutlined from '@mui/icons-material/HourglassEmptyOutlined'
import ScheduleOutlined from '@mui/icons-material/ScheduleOutlined'
import TaskAltOutlined from '@mui/icons-material/TaskAltOutlined'
import ViewKanbanOutlined from '@mui/icons-material/ViewKanbanOutlined'
import { useQuery } from '@tanstack/react-query'
import { Bar, BarChart, CartesianGrid, Cell, Legend, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { dashboardApi, jiraApi, reportApi, worklogApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { PHASES, type Jira } from '../api/types'
import { useChartTheme } from '../components/charts'
import { EmptyState, PageHeader, PhaseChip, ProgressBar, Section, SoftChip, StatCard, UserAvatar, label } from '../components/ui'
import { CHART_COLORS, PHASE_COLORS, stla } from '../design/colors'
import { useAppSelector } from '../store/store'
import { daysSince, formatShortDate, monthLabel, shortMonthLabel, todayIso } from '../utils/dates'
import { Link as RouterLink, useNavigate } from 'react-router-dom'

function greeting() {
  const hour = new Date().getHours()
  return hour < 12 ? 'Good morning' : hour < 18 ? 'Good afternoon' : 'Good evening'
}

interface Attention {
  jira: Jira
  reasons: { text: string; color: string }[]
}

function attentionList(jiras: Jira[]): Attention[] {
  return jiras
    .filter((j) => j.phase !== 'DEPLOYED' && j.phase !== 'CLOSED')
    .map((jira) => {
      const reasons: Attention['reasons'] = []
      if (jira.overdue) reasons.push({ text: 'Overdue', color: stla.tangerine })
      if (jira.openBlockers > 0) reasons.push({ text: `${jira.openBlockers} blocker${jira.openBlockers > 1 ? 's' : ''}`, color: stla.tangerine })
      if (!jira.latestUpdate) reasons.push({ text: 'No updates yet', color: stla.orange })
      else if (daysSince(jira.latestUpdate.date) >= 3) reasons.push({ text: `No update for ${daysSince(jira.latestUpdate.date)} days`, color: stla.orange })
      return { jira, reasons }
    })
    .filter((a) => a.reasons.length > 0)
    .sort((a, b) => b.reasons.length - a.reasons.length || a.jira.jiraKey.localeCompare(b.jira.jiraKey, undefined, { numeric: true }))
}

export function DashboardPage() {
  const theme = useTheme()
  const chart = useChartTheme()
  const navigate = useNavigate()
  const user = useAppSelector((s) => s.auth.user)
  const month = useAppSelector((s) => s.ui.month)

  const dashboard = useQuery({ queryKey: ['dashboard', 'project', month], queryFn: () => dashboardApi.project(month || undefined) })
  const jiras = useQuery({ queryKey: ['jiras', { month, scope: 'dashboard' }], queryFn: () => jiraApi.list({ month: month || undefined }) })
  const today = useQuery({ queryKey: ['reports', 'daily', todayIso()], queryFn: () => reportApi.daily(todayIso()) })
  const recent = useQuery({ queryKey: ['worklogs', 'recent'], queryFn: () => worklogApi.recent(8) })
  const mine = useQuery({
    queryKey: ['jiras', { mine: true, scope: 'dashboard' }],
    queryFn: () => jiraApi.list({ mine: true }),
    enabled: !!user && user.role !== 'VIEWER' && user.role !== 'ADMIN',
  })

  if (dashboard.error) return <Alert severity="error">{errorMessage(dashboard.error)}</Alert>
  const data = dashboard.data
  const phases = data ? PHASES.map((p) => ({ phase: p, name: label(p), count: data.phaseDistribution[p] ?? 0 })) : []
  const attention = attentionList(jiras.data ?? []).slice(0, 7)
  const myOpen = (mine.data ?? []).filter((j) => j.phase !== 'DEPLOYED' && j.phase !== 'CLOSED')
  const firstName = user?.name.split(' ')[0] ?? ''

  return (
    <>
      <PageHeader
        title={`${greeting()}, ${firstName}`}
        subtitle={`${month ? monthLabel(month) : 'All months'} overview of delivery progress`}
        actions={
          <Button variant="contained" component={RouterLink} to="/reports/daily">
            Today's report
          </Button>
        }
      />

      <Grid container spacing={2} sx={{ mb: 3 }}>
        {[
          { title: 'Total Jira', value: data?.total, icon: <ViewKanbanOutlined />, color: stla.blue },
          { title: 'In progress', value: data?.inProgress, icon: <AutorenewRounded />, color: stla.blue2 },
          { title: 'Completed', value: data?.completed, icon: <TaskAltOutlined />, color: stla.mint },
          { title: 'Blocked', value: data?.blocked, icon: <BlockOutlined />, color: stla.tangerine },
          { title: 'Overdue', value: data?.overdue, icon: <ScheduleOutlined />, color: stla.burntOrange },
          { title: 'Updates today', value: today.data?.summary.updates, icon: <EditNoteOutlined />, color: stla.mint },
          { title: 'Awaiting an update', value: today.data?.summary.jiraWithoutUpdate, icon: <HourglassEmptyOutlined />, color: stla.orange },
        ].map((card) => (
          <Grid key={card.title} size={{ xs: 6, md: 4, xl: 'grow' }}>
            {card.value === undefined ? (
              <Skeleton variant="rounded" height={84} />
            ) : (
              <StatCard title={card.title} value={card.value} icon={card.icon} color={card.color} />
            )}
          </Grid>
        ))}
      </Grid>

      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid size={{ xs: 12, lg: 4 }}>
          <Section title="Jira by phase" sx={{ height: '100%' }}>
            {!data ? (
              <Skeleton variant="rounded" height={260} />
            ) : data.total === 0 ? (
              <EmptyState icon={<ViewKanbanOutlined />} title="No Jira in this period" />
            ) : (
              <>
                <Box sx={{ height: 200 }}>
                  <ResponsiveContainer>
                    <PieChart>
                      <Pie data={phases} dataKey="count" nameKey="name" innerRadius={55} outerRadius={85} paddingAngle={2} stroke="none">
                        {phases.map((p) => (
                          <Cell key={p.phase} fill={PHASE_COLORS[p.phase]} />
                        ))}
                      </Pie>
                      <Tooltip {...chart.tooltip} />
                    </PieChart>
                  </ResponsiveContainer>
                </Box>
                <Box sx={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 0.75, mt: 1 }}>
                  {phases.map((p) => (
                    <Box key={p.phase} sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                      <Box sx={{ width: 10, height: 10, borderRadius: '50%', bgcolor: PHASE_COLORS[p.phase] }} />
                      <Typography variant="caption" sx={{ flex: 1 }} noWrap>
                        {p.name}
                      </Typography>
                      <Typography variant="caption" sx={{ fontWeight: 700 }}>
                        {p.count}
                      </Typography>
                    </Box>
                  ))}
                </Box>
              </>
            )}
          </Section>
        </Grid>
        <Grid size={{ xs: 12, lg: 8 }}>
          <Section title="Monthly trend" subtitle="Jira created, closed and delayed per month" sx={{ height: '100%' }}>
            {!data ? (
              <Skeleton variant="rounded" height={260} />
            ) : (
              <Box sx={{ height: 270 }}>
                <ResponsiveContainer>
                  <BarChart data={data.monthlyTrend.map((m) => ({ ...m, label: shortMonthLabel(m.month) }))} barGap={4}>
                    <CartesianGrid strokeDasharray="3 3" stroke={chart.grid} vertical={false} />
                    <XAxis dataKey="label" tick={chart.tick} axisLine={false} tickLine={false} />
                    <YAxis allowDecimals={false} tick={chart.tick} axisLine={false} tickLine={false} />
                    <Tooltip {...chart.tooltip} cursor={{ fill: theme.palette.action.hover }} />
                    <Legend wrapperStyle={chart.legend} itemSorter={null} />
                    <Bar dataKey="created" name="Created" fill={CHART_COLORS[0]} radius={[4, 4, 0, 0]} />
                    <Bar dataKey="closed" name="Closed" fill={CHART_COLORS[1]} radius={[4, 4, 0, 0]} />
                    <Bar dataKey="delayed" name="Delayed" fill={CHART_COLORS[3]} radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </Box>
            )}
          </Section>
        </Grid>
      </Grid>

      <Grid container spacing={2}>
        <Grid size={{ xs: 12, lg: 7 }}>
          <Section title="Needs attention" subtitle="Overdue, blocked or without a recent update" padded={false} sx={{ height: '100%' }}>
            {jiras.isLoading ? (
              <Box sx={{ p: 2.5 }}>
                <Skeleton variant="rounded" height={160} />
              </Box>
            ) : attention.length === 0 ? (
              <EmptyState icon={<TaskAltOutlined />} title="Everything is on track" description="No overdue, blocked or stale Jira right now." />
            ) : (
              <List disablePadding sx={{ pt: 1 }}>
                {attention.map(({ jira, reasons }) => (
                  <ListItemButton key={jira.id} onClick={() => navigate(`/jiras/${jira.id}`)} divider>
                    <ListItemText
                      primary={
                        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
                          <Typography variant="body2" sx={{ fontWeight: 700 }}>
                            {jira.jiraKey}
                          </Typography>
                          <PhaseChip phase={jira.phase} />
                          {reasons.map((r) => (
                            <SoftChip key={r.text} text={r.text} color={r.color} dot />
                          ))}
                        </Box>
                      }
                      secondary={jira.title}
                      slotProps={{ secondary: { noWrap: true } }}
                    />
                  </ListItemButton>
                ))}
              </List>
            )}
          </Section>
        </Grid>
        <Grid size={{ xs: 12, lg: 5 }}>
          <Section title="Recent activity" subtitle="Latest daily updates across all Jira" padded={false} sx={{ height: '100%' }}>
            {recent.isLoading ? (
              <Box sx={{ p: 2.5 }}>
                <Skeleton variant="rounded" height={160} />
              </Box>
            ) : (recent.data ?? []).length === 0 ? (
              <EmptyState icon={<EditNoteOutlined />} title="No updates yet" description="Daily updates posted on a Jira show up here." />
            ) : (
              <List disablePadding sx={{ pt: 1 }}>
                {(recent.data ?? []).map((entry) => (
                  <ListItemButton key={entry.id} onClick={() => navigate(`/jiras/${entry.jiraId}?tab=timeline`)} divider sx={{ alignItems: 'flex-start', gap: 1.5 }}>
                    <UserAvatar name={entry.author} size={30} tooltip={false} />
                    <ListItemText
                      primary={
                        <Typography variant="body2">
                          <strong>{entry.author}</strong> on <strong>{entry.jiraKey}</strong>
                          <Typography component="span" variant="caption" color="text.secondary">
                            {' '}
                            - {formatShortDate(entry.entryDate)}
                          </Typography>
                        </Typography>
                      }
                      secondary={entry.completedToday ?? entry.statusNote ?? entry.comments ?? entry.nextSteps ?? entry.blockers ?? entry.testingActivities ?? 'Status update'}
                      slotProps={{ secondary: { sx: { display: '-webkit-box', WebkitLineClamp: 2, WebkitBoxOrient: 'vertical', overflow: 'hidden' } } }}
                    />
                  </ListItemButton>
                ))}
              </List>
            )}
          </Section>
        </Grid>
        {myOpen.length > 0 && (
          <Grid size={12}>
            <Section title="My open work" subtitle="Jira assigned to you" padded={false}>
              <List disablePadding sx={{ pt: 1 }}>
                {myOpen.map((jira) => (
                  <ListItemButton key={jira.id} onClick={() => navigate(`/jiras/${jira.id}`)} divider>
                    <ListItemText primary={`${jira.jiraKey} - ${jira.title}`} secondary={jira.latestUpdate?.nextSteps ? `Next: ${jira.latestUpdate.nextSteps}` : undefined} slotProps={{ primary: { noWrap: true }, secondary: { noWrap: true } }} />
                    <Chip size="small" variant="outlined" label={label(jira.phase)} sx={{ mx: 2 }} />
                    <Box sx={{ width: 160 }}>
                      <ProgressBar value={jira.progressPercent} />
                    </Box>
                  </ListItemButton>
                ))}
              </List>
            </Section>
          </Grid>
        )}
      </Grid>
    </>
  )
}
