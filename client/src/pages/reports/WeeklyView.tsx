import {
  Alert,
  Box,
  Grid,
  Link,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'
import BlockOutlined from '@mui/icons-material/BlockOutlined'
import EditNoteOutlined from '@mui/icons-material/EditNoteOutlined'
import FiberNewOutlined from '@mui/icons-material/FiberNewOutlined'
import HourglassEmptyOutlined from '@mui/icons-material/HourglassEmptyOutlined'
import NorthEastRounded from '@mui/icons-material/NorthEastRounded'
import SouthWestRounded from '@mui/icons-material/SouthWestRounded'
import TaskAltOutlined from '@mui/icons-material/TaskAltOutlined'
import ViewKanbanOutlined from '@mui/icons-material/ViewKanbanOutlined'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { reportApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { PHASES, type Phase } from '../../api/types'
import { useChartTheme } from '../../components/charts'
import { EmptyState, Section, SoftChip, StatCard, label } from '../../components/ui'
import { CHART_COLORS, PHASE_COLORS, stla } from '../../design/colors'
import { addDays, formatShortDate, formatTime, formatWeekday, startOfWeek, todayIso } from '../../utils/dates'
import { PeriodNav } from './PeriodNav'

const asPhase = (value: string) => value as Phase

function PhaseCell({ phase }: { phase?: string }) {
  return phase ? <SoftChip text={label(phase)} color={PHASE_COLORS[asPhase(phase)] ?? stla.grey500} /> : <Typography variant="body2">-</Typography>
}

export function WeeklyView() {
  const chart = useChartTheme()
  const [anchor, setAnchor] = useState(todayIso())
  const report = useQuery({ queryKey: ['reports', 'weekly', startOfWeek(anchor)], queryFn: () => reportApi.weekly(anchor) })

  if (report.error) return <Alert severity="error">{errorMessage(report.error)}</Alert>
  const data = report.data
  const s = data?.summary

  return (
    <>
      <PeriodNav
        title={data ? `${formatShortDate(data.weekStart)} - ${formatShortDate(data.weekEnd)}` : 'Week'}
        subtitle={data ? `Week of ${data.weekStart}` : undefined}
        onPrev={() => setAnchor(addDays(anchor, -7))}
        onNext={() => setAnchor(addDays(anchor, 7))}
        onToday={() => setAnchor(todayIso())}
        todayLabel="This week"
      />

      <Grid container spacing={2} sx={{ mb: 3 }}>
        {[
          { title: 'Updates posted', value: s?.updates, icon: <EditNoteOutlined />, color: stla.blue },
          { title: 'Jira with activity', value: s?.jiraWithActivity, icon: <ViewKanbanOutlined />, color: stla.blue2 },
          { title: 'Created', value: s?.created, icon: <FiberNewOutlined />, color: stla.orange },
          { title: 'Completed', value: s?.completed, icon: <TaskAltOutlined />, color: stla.mint },
          { title: 'Pending at week end', value: s?.pendingAtEnd, icon: <HourglassEmptyOutlined />, color: stla.burntOrange },
          { title: 'Moved forward', value: s?.movedForward, icon: <NorthEastRounded />, color: stla.mint },
          { title: 'Moved back', value: s?.movedBackward, icon: <SouthWestRounded />, color: stla.tangerine },
          { title: 'Blocked now', value: s?.blockedNow, icon: <BlockOutlined />, color: stla.tangerine },
        ].map((card) => (
          <Grid key={card.title} size={{ xs: 6, md: 3, xl: 'grow' }}>
            {card.value === undefined ? <Skeleton variant="rounded" height={84} /> : <StatCard title={card.title} value={card.value} icon={card.icon} color={card.color} />}
          </Grid>
        ))}
      </Grid>

      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid size={{ xs: 12, lg: 6 }}>
          <Section title="Activity by day" subtitle="Updates, completed items and status movements" sx={{ height: '100%' }}>
            {!data ? (
              <Skeleton variant="rounded" height={240} />
            ) : (
              <Box sx={{ height: 260 }}>
                <ResponsiveContainer>
                  <BarChart data={data.days.map((d) => ({ ...d, label: `${formatWeekday(d.date)} ${Number(d.date.slice(8, 10))}` }))} barGap={3}>
                    <CartesianGrid strokeDasharray="3 3" stroke={chart.grid} vertical={false} />
                    <XAxis dataKey="label" tick={chart.tick} axisLine={false} tickLine={false} interval={0} />
                    <YAxis allowDecimals={false} tick={chart.tick} axisLine={false} tickLine={false} />
                    <Tooltip {...chart.tooltip} />
                    <Legend wrapperStyle={chart.legend} itemSorter={null} />
                    <Bar dataKey="updates" name="Updates" fill={CHART_COLORS[0]} radius={[4, 4, 0, 0]} />
                    <Bar dataKey="completedItems" name="Completed items" fill={CHART_COLORS[1]} radius={[4, 4, 0, 0]} />
                    <Bar dataKey="movements" name="Movements" fill={CHART_COLORS[2]} radius={[4, 4, 0, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </Box>
            )}
          </Section>
        </Grid>
        <Grid size={{ xs: 12, lg: 6 }}>
          <Section title="Jira by phase" subtitle="At the start and at the end of the week" sx={{ height: '100%' }}>
            {!data ? (
              <Skeleton variant="rounded" height={240} />
            ) : (
              <Box sx={{ height: 300 }}>
                <ResponsiveContainer>
                  <BarChart
                    layout="vertical"
                    data={PHASES.map((p) => ({ name: label(p), start: data.phaseAtStart[p] ?? 0, end: data.phaseAtEnd[p] ?? 0 }))}
                    barGap={2}
                    margin={{ right: 16 }}
                  >
                    <CartesianGrid strokeDasharray="3 3" stroke={chart.grid} horizontal={false} />
                    <XAxis type="number" allowDecimals={false} tick={chart.tick} axisLine={false} tickLine={false} />
                    <YAxis type="category" dataKey="name" width={118} tick={chart.tick} axisLine={false} tickLine={false} interval={0} />
                    <Tooltip {...chart.tooltip} />
                    <Legend wrapperStyle={chart.legend} itemSorter={null} />
                    <Bar dataKey="start" name="Start of week" fill={CHART_COLORS[4]} radius={[0, 4, 4, 0]} />
                    <Bar dataKey="end" name="End of week" fill={CHART_COLORS[1]} radius={[0, 4, 4, 0]} />
                  </BarChart>
                </ResponsiveContainer>
              </Box>
            )}
          </Section>
        </Grid>
      </Grid>

      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid size={{ xs: 12, lg: 5 }}>
          <Section title="Movement across statuses" subtitle="How many Jira moved between each pair of phases" sx={{ height: '100%' }}>
            {data && data.movementMatrix.length === 0 ? (
              <EmptyState title="No status changes this week" />
            ) : (
              <Box sx={{ display: 'grid', gap: 1.25 }}>
                {(data?.movementMatrix ?? []).map((cell) => (
                  <Box key={`${cell.from}-${cell.to}`} sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
                    <PhaseCell phase={cell.from} />
                    <ArrowForwardRounded sx={{ fontSize: 16, color: 'text.secondary' }} />
                    <PhaseCell phase={cell.to} />
                    <Box sx={{ flexGrow: 1 }} />
                    <Typography variant="subtitle2">{cell.count}</Typography>
                  </Box>
                ))}
              </Box>
            )}
          </Section>
        </Grid>
        <Grid size={{ xs: 12, lg: 7 }}>
          <Section title="Status changes" subtitle="Every transition this week" sx={{ height: '100%' }}>
            {data && data.movements.length === 0 ? (
              <EmptyState title="No status changes this week" />
            ) : (
              <Box sx={{ display: 'grid', gap: 1.25 }}>
                {(data?.movements ?? []).map((m, i) => (
                  <Box key={i} sx={{ display: 'flex', gap: 1, alignItems: 'center', flexWrap: 'wrap' }}>
                    <Link component={RouterLink} to={`/jiras/${m.jiraId}?tab=timeline`} underline="hover" sx={{ fontWeight: 700 }}>
                      {m.jiraKey}
                    </Link>
                    <PhaseCell phase={m.from} />
                    <ArrowForwardRounded sx={{ fontSize: 16, color: 'text.secondary' }} />
                    <PhaseCell phase={m.to} />
                    <Typography variant="caption" color="text.secondary">
                      {formatShortDate(m.at.slice(0, 10))} {formatTime(m.at)} - {m.by ?? 'System'}
                    </Typography>
                  </Box>
                ))}
              </Box>
            )}
          </Section>
        </Grid>
      </Grid>

      <Section title="Progress summary" subtitle="Completed versus pending work for every Jira with activity this week" padded={false}>
        <TableContainer>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Jira</TableCell>
                <TableCell>Phase (start to end)</TableCell>
                <TableCell>Progress</TableCell>
                <TableCell align="right">Updates</TableCell>
                <TableCell align="right">Blockers</TableCell>
                <TableCell>Last update</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {(data?.jiras ?? []).map((j) => (
                <TableRow key={j.jiraId} hover>
                  <TableCell>
                    <Link component={RouterLink} to={`/jiras/${j.jiraId}?tab=timeline`} underline="hover" sx={{ fontWeight: 700 }}>
                      {j.jiraKey}
                    </Link>{' '}
                    <Typography component="span" variant="body2" color="text.secondary">
                      {j.title}
                    </Typography>
                  </TableCell>
                  <TableCell>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75 }}>
                      <PhaseCell phase={j.phaseAtStart} />
                      {j.phaseAtStart !== j.phaseAtEnd && (
                        <>
                          <ArrowForwardRounded sx={{ fontSize: 16, color: 'text.secondary' }} />
                          <PhaseCell phase={j.phaseAtEnd} />
                        </>
                      )}
                    </Box>
                  </TableCell>
                  <TableCell>
                    {j.progressEnd === undefined || j.progressEnd === null
                      ? '-'
                      : j.progressStart !== undefined && j.progressStart !== null && j.progressStart !== j.progressEnd
                        ? `${j.progressStart}% to ${j.progressEnd}%`
                        : `${j.progressEnd}%`}
                  </TableCell>
                  <TableCell align="right">{j.updates}</TableCell>
                  <TableCell align="right">{j.openBlockers}</TableCell>
                  <TableCell>{j.lastUpdate ? formatShortDate(j.lastUpdate) : '-'}</TableCell>
                </TableRow>
              ))}
              {data && data.jiras.length === 0 && (
                <TableRow>
                  <TableCell colSpan={6}>
                    <Typography color="text.secondary">No Jira had activity in this week.</Typography>
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </TableContainer>
      </Section>
    </>
  )
}
