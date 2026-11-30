import {
  Alert,
  Box,
  Grid,
  Skeleton,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material'
import AccessTimeOutlined from '@mui/icons-material/AccessTimeOutlined'
import EditNoteOutlined from '@mui/icons-material/EditNoteOutlined'
import FiberNewOutlined from '@mui/icons-material/FiberNewOutlined'
import GroupsOutlined from '@mui/icons-material/GroupsOutlined'
import HourglassEmptyOutlined from '@mui/icons-material/HourglassEmptyOutlined'
import InputOutlined from '@mui/icons-material/InputOutlined'
import PercentOutlined from '@mui/icons-material/PercentOutlined'
import TaskAltOutlined from '@mui/icons-material/TaskAltOutlined'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Bar, CartesianGrid, Cell, ComposedChart, Legend, Line, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis, BarChart } from 'recharts'
import { reportApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { useChartTheme } from '../../components/charts'
import { EmptyState, ProgressBar, Section, StatCard, UserAvatar, label } from '../../components/ui'
import { CHART_COLORS, stla } from '../../design/colors'
import { addDays, addMonths, currentMonth, formatShortDate, monthLabel, shortMonthLabel } from '../../utils/dates'
import { PeriodNav } from './PeriodNav'

/** Names each week by its range inside the month, so a one-day first week reads "Nov 1" rather than "Week of Nov 1". */
function weekRanges(weeks: { weekStart: string }[], month: string) {
  const monthEnd = addDays(`${addMonths(month, 1)}-01`, -1)
  return weeks.map((week, i) => {
    const end = i + 1 < weeks.length ? addDays(weeks[i + 1].weekStart, -1) : monthEnd
    return end === week.weekStart ? formatShortDate(week.weekStart) : `${formatShortDate(week.weekStart)} - ${formatShortDate(end)}`
  })
}

export function MonthlyView() {
  const chart = useChartTheme()
  const [month, setMonth] = useState(currentMonth())
  const report = useQuery({ queryKey: ['reports', 'monthly', month], queryFn: () => reportApi.monthly(month) })

  if (report.error) return <Alert severity="error">{errorMessage(report.error)}</Alert>
  const data = report.data
  const s = data?.summary
  const closedByType = data ? Object.entries(data.closedByType).filter(([, count]) => count > 0).map(([type, count]) => ({ name: label(type), count })) : []
  const ranges = data ? weekRanges(data.weeks, month) : []

  return (
    <>
      <PeriodNav
        title={monthLabel(month)}
        onPrev={() => setMonth(addMonths(month, -1))}
        onNext={() => setMonth(addMonths(month, 1))}
        onToday={() => setMonth(currentMonth())}
        todayLabel="This month"
      />

      <Grid container spacing={2} sx={{ mb: 3 }}>
        {[
          { title: 'Created', value: s?.created, icon: <FiberNewOutlined />, color: stla.orange },
          { title: 'Closed', value: s?.closed, icon: <TaskAltOutlined />, color: stla.mint },
          { title: 'Carried in', value: s?.carriedIn, icon: <InputOutlined />, color: stla.blue2 },
          { title: 'Open at month end', value: s?.openAtEnd, icon: <HourglassEmptyOutlined />, color: stla.burntOrange },
          { title: 'Closure rate', value: s ? `${s.closureRate}%` : undefined, icon: <PercentOutlined />, color: stla.blue },
          { title: 'Avg. days to close', value: s?.avgCycleDays, icon: <AccessTimeOutlined />, color: stla.blue2 },
          { title: 'Updates posted', value: s?.updates, icon: <EditNoteOutlined />, color: stla.blue },
          { title: 'Active contributors', value: s?.activeContributors, icon: <GroupsOutlined />, color: stla.mint },
        ].map((card) => (
          <Grid key={card.title} size={{ xs: 6, md: 3, xl: 'grow' }}>
            {card.value === undefined ? <Skeleton variant="rounded" height={84} /> : <StatCard title={card.title} value={card.value} icon={card.icon} color={card.color} />}
          </Grid>
        ))}
      </Grid>

      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid size={{ xs: 12, lg: 7 }}>
          <Section title="Trend" subtitle="Created, closed and still-open Jira over the last six months" sx={{ height: '100%' }}>
            {!data ? (
              <Skeleton variant="rounded" height={260} />
            ) : (
              <Box sx={{ height: 280 }}>
                <ResponsiveContainer>
                  <ComposedChart data={data.trend.map((t) => ({ ...t, label: shortMonthLabel(t.month) }))} barGap={4}>
                    <CartesianGrid strokeDasharray="3 3" stroke={chart.grid} vertical={false} />
                    <XAxis dataKey="label" tick={chart.tick} axisLine={false} tickLine={false} />
                    <YAxis allowDecimals={false} tick={chart.tick} axisLine={false} tickLine={false} />
                    <Tooltip {...chart.tooltip} />
                    <Legend wrapperStyle={chart.legend} itemSorter={null} />
                    <Bar dataKey="created" name="Created" fill={CHART_COLORS[0]} radius={[4, 4, 0, 0]} />
                    <Bar dataKey="closed" name="Closed" fill={CHART_COLORS[1]} radius={[4, 4, 0, 0]} />
                    <Line type="monotone" dataKey="openAtEnd" name="Open at month end" stroke={CHART_COLORS[3]} strokeWidth={2.5} dot={{ r: 3 }} />
                  </ComposedChart>
                </ResponsiveContainer>
              </Box>
            )}
          </Section>
        </Grid>
        <Grid size={{ xs: 12, lg: 5 }}>
          <Section title="Closed by type" subtitle={`Jira closed in ${monthLabel(month)}`} sx={{ height: '100%' }}>
            {!data ? (
              <Skeleton variant="rounded" height={260} />
            ) : closedByType.length === 0 ? (
              <EmptyState icon={<TaskAltOutlined />} title="Nothing closed this month" />
            ) : (
              <Box sx={{ height: 280 }}>
                <ResponsiveContainer>
                  <PieChart>
                    <Pie data={closedByType} dataKey="count" nameKey="name" innerRadius={55} outerRadius={90} paddingAngle={2} stroke="none" label>
                      {closedByType.map((_, i) => (
                        <Cell key={i} fill={CHART_COLORS[i % CHART_COLORS.length]} />
                      ))}
                    </Pie>
                    <Tooltip {...chart.tooltip} />
                    <Legend wrapperStyle={chart.legend} />
                  </PieChart>
                </ResponsiveContainer>
              </Box>
            )}
          </Section>
        </Grid>
      </Grid>

      <Section title="Week by week" subtitle="Created, closed and updates within the month" sx={{ mb: 2 }}>
        {!data ? (
          <Skeleton variant="rounded" height={200} />
        ) : (
          <Box sx={{ height: 220 }}>
            <ResponsiveContainer>
              <BarChart data={data.weeks.map((w, i) => ({ ...w, label: ranges[i] }))} barGap={4}>
                <CartesianGrid strokeDasharray="3 3" stroke={chart.grid} vertical={false} />
                <XAxis dataKey="label" tick={chart.tick} axisLine={false} tickLine={false} />
                <YAxis allowDecimals={false} tick={chart.tick} axisLine={false} tickLine={false} />
                <Tooltip {...chart.tooltip} />
                <Legend wrapperStyle={chart.legend} itemSorter={null} />
                <Bar dataKey="created" name="Created" fill={CHART_COLORS[0]} radius={[4, 4, 0, 0]} />
                <Bar dataKey="closed" name="Closed" fill={CHART_COLORS[1]} radius={[4, 4, 0, 0]} />
                <Bar dataKey="updates" name="Updates" fill={CHART_COLORS[2]} radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </Box>
        )}
      </Section>

      <Section title="Team performance" subtitle="Jira handled, closed and updates posted per team member" padded={false}>
        <TableContainer>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Team member</TableCell>
                <TableCell>Role</TableCell>
                <TableCell align="right">Assigned</TableCell>
                <TableCell align="right">Closed</TableCell>
                <TableCell sx={{ minWidth: 150 }}>Completion</TableCell>
                <TableCell align="right">Updates</TableCell>
                <TableCell align="right">Active days</TableCell>
                <TableCell align="right">Blocked</TableCell>
                <TableCell align="right">Overdue</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {(data?.team ?? []).map((m) => (
                <TableRow key={m.userId} hover>
                  <TableCell>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
                      <UserAvatar name={m.name} size={28} tooltip={false} />
                      <Typography variant="body2" sx={{ fontWeight: 600 }}>
                        {m.name}
                      </Typography>
                    </Box>
                  </TableCell>
                  <TableCell>{label(m.role)}</TableCell>
                  <TableCell align="right">{m.assigned}</TableCell>
                  <TableCell align="right">{m.completed}</TableCell>
                  <TableCell>
                    <ProgressBar value={m.completionRate} />
                  </TableCell>
                  <TableCell align="right">{m.updates}</TableCell>
                  <TableCell align="right">{m.activeDays}</TableCell>
                  <TableCell align="right">{m.blocked}</TableCell>
                  <TableCell align="right">{m.overdue}</TableCell>
                </TableRow>
              ))}
              {data && data.team.length === 0 && (
                <TableRow>
                  <TableCell colSpan={9}>
                    <Typography color="text.secondary">No business analysts, developers or testers yet.</Typography>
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
