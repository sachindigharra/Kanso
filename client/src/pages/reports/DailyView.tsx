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
import CheckCircleOutlined from '@mui/icons-material/CheckCircleOutlined'
import EditNoteOutlined from '@mui/icons-material/EditNoteOutlined'
import HourglassEmptyOutlined from '@mui/icons-material/HourglassEmptyOutlined'
import TaskAltOutlined from '@mui/icons-material/TaskAltOutlined'
import ViewKanbanOutlined from '@mui/icons-material/ViewKanbanOutlined'
import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { reportApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import type { Phase } from '../../api/types'
import { EmptyState, PhaseChip, PriorityChip, ProgressBar, Section, SoftChip, StatCard, UserAvatar, label } from '../../components/ui'
import { PHASE_COLORS, stla } from '../../design/colors'
import { addDays, formatLongDate, formatShortDate, formatTime, relativeDay, todayIso } from '../../utils/dates'
import { PeriodNav } from './PeriodNav'

function JiraLink({ id, jiraKey, title }: { id: number; jiraKey: string; title?: string }) {
  return (
    <Link component={RouterLink} to={`/jiras/${id}?tab=timeline`} underline="hover" sx={{ fontWeight: 700 }}>
      {jiraKey}
      {title && (
        <Typography component="span" variant="body2" color="text.secondary" sx={{ fontWeight: 400 }}>
          {' '}
          {title}
        </Typography>
      )}
    </Link>
  )
}

const asPhase = (value: string) => value as Phase

export function DailyView() {
  const [date, setDate] = useState(todayIso())
  const report = useQuery({ queryKey: ['reports', 'daily', date], queryFn: () => reportApi.daily(date) })

  if (report.error) return <Alert severity="error">{errorMessage(report.error)}</Alert>
  const data = report.data
  const s = data?.summary

  // Group "completed today" by Jira so each ticket reads as one block.
  const completedByJira = new Map<number, { key: string; title: string; items: NonNullable<typeof data>['completed'] }>()
  data?.completed.forEach((c) => {
    const group = completedByJira.get(c.jiraId) ?? { key: c.jiraKey, title: c.title, items: [] }
    group.items = [...group.items, c]
    completedByJira.set(c.jiraId, group)
  })

  return (
    <>
      <PeriodNav
        title={formatLongDate(date)}
        subtitle={relativeDay(date) ?? undefined}
        onPrev={() => setDate(addDays(date, -1))}
        onNext={() => setDate(addDays(date, 1))}
        onToday={() => setDate(todayIso())}
        todayLabel="Today"
      />

      <Grid container spacing={2} sx={{ mb: 3 }}>
        {[
          { title: 'Updates posted', value: s?.updates, icon: <EditNoteOutlined />, color: stla.blue },
          { title: 'Jira updated', value: s?.jiraUpdated, icon: <ViewKanbanOutlined />, color: stla.blue2 },
          { title: 'Items completed', value: s?.completedItems, icon: <TaskAltOutlined />, color: stla.mint },
          { title: 'Blocked Jira', value: s?.blockedJira, icon: <BlockOutlined />, color: stla.tangerine },
          { title: 'Open Jira', value: s?.openJira, icon: <ViewKanbanOutlined />, color: stla.burntOrange },
          { title: 'Without an update', value: s?.jiraWithoutUpdate, icon: <HourglassEmptyOutlined />, color: stla.orange },
        ].map((card) => (
          <Grid key={card.title} size={{ xs: 6, md: 4, xl: 'grow' }}>
            {card.value === undefined ? (
              <Skeleton variant="rounded" height={84} />
            ) : (
              <StatCard title={card.title} value={card.value} icon={card.icon} color={card.color} hint={card.title === 'Updates posted' ? `${s?.contributors ?? 0} contributor(s)` : undefined} />
            )}
          </Grid>
        ))}
      </Grid>

      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid size={{ xs: 12, lg: 7 }}>
          <Section title="Activities completed" subtitle="What the team reports as done on this day" sx={{ height: '100%' }}>
            {!data ? (
              <Skeleton variant="rounded" height={140} />
            ) : completedByJira.size === 0 ? (
              <EmptyState icon={<CheckCircleOutlined />} title="Nothing recorded as completed" description="Updates with a 'completed today' note appear here." />
            ) : (
              <Box sx={{ display: 'grid', gap: 2 }}>
                {[...completedByJira.entries()].map(([id, group]) => (
                  <Box key={id}>
                    <JiraLink id={id} jiraKey={group.key} title={group.title} />
                    {group.items.map((item, i) => (
                      <Box key={i} sx={{ display: 'flex', gap: 1.25, mt: 1, alignItems: 'flex-start' }}>
                        <UserAvatar name={item.author} size={24} tooltip={false} />
                        <Box>
                          <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}>
                            {item.text}
                          </Typography>
                          <Typography variant="caption" color="text.secondary">
                            {item.author} ({label(item.role)})
                            {item.progressPercent !== undefined && item.progressPercent !== null ? ` - progress ${item.progressPercent}%` : ''}
                          </Typography>
                        </Box>
                      </Box>
                    ))}
                  </Box>
                ))}
              </Box>
            )}
          </Section>
        </Grid>
        <Grid size={{ xs: 12, lg: 5 }}>
          <Section title="Blockers" subtitle="Open tracked blockers and blockers reported on this day" sx={{ height: '100%' }}>
            {!data ? (
              <Skeleton variant="rounded" height={140} />
            ) : data.blockers.length === 0 ? (
              <EmptyState icon={<BlockOutlined />} title="No blockers" description="Nothing is blocking the team." />
            ) : (
              <Box sx={{ display: 'grid', gap: 1.75 }}>
                {data.blockers.map((b, i) => (
                  <Box key={i}>
                    <Box sx={{ display: 'flex', gap: 1, alignItems: 'center', flexWrap: 'wrap' }}>
                      <JiraLink id={b.jiraId} jiraKey={b.jiraKey} />
                      <SoftChip text={b.source === 'TRACKED' ? 'Tracked' : 'Reported today'} color={b.source === 'TRACKED' ? stla.tangerine : stla.orange} dot />
                      {b.source === 'TRACKED' && (
                        <Typography variant="caption" color="text.secondary">
                          open {b.ageDays} day{b.ageDays === 1 ? '' : 's'}
                        </Typography>
                      )}
                    </Box>
                    <Typography variant="body2">{b.text}</Typography>
                    {b.reportedBy && (
                      <Typography variant="caption" color="text.secondary">
                        Raised by {b.reportedBy}
                      </Typography>
                    )}
                  </Box>
                ))}
              </Box>
            )}
          </Section>
        </Grid>
      </Grid>

      <Section title="Open tasks" subtitle="Everything not yet deployed or closed. Jira without an update on this day are flagged." padded={false} sx={{ mb: 2 }}>
        <TableContainer>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>Jira</TableCell>
                <TableCell>Phase</TableCell>
                <TableCell>Owner</TableCell>
                <TableCell sx={{ minWidth: 140 }}>Progress</TableCell>
                <TableCell>Priority</TableCell>
                <TableCell>Due</TableCell>
                <TableCell>Update</TableCell>
                <TableCell sx={{ minWidth: 220 }}>Next steps</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {(data?.openTasks ?? []).map((t) => (
                <TableRow key={t.jiraId} hover>
                  <TableCell>
                    <JiraLink id={t.jiraId} jiraKey={t.jiraKey} title={t.title} />
                  </TableCell>
                  <TableCell>
                    <PhaseChip phase={t.phase} />
                  </TableCell>
                  <TableCell>{t.owner ?? '-'}</TableCell>
                  <TableCell>
                    <ProgressBar value={t.progressPercent} />
                  </TableCell>
                  <TableCell>
                    <PriorityChip priority={t.priority} />
                  </TableCell>
                  <TableCell sx={{ whiteSpace: 'nowrap', color: t.overdue ? 'error.main' : undefined, fontWeight: t.overdue ? 700 : undefined }}>
                    {t.dueDate ? formatShortDate(t.dueDate) : '-'}
                  </TableCell>
                  <TableCell>
                    {t.updatedOnDate ? (
                      <SoftChip text="Updated" color={stla.mint} />
                    ) : (
                      <SoftChip text={t.lastUpdate ? `Last ${formatShortDate(t.lastUpdate)}` : 'No update'} color={stla.orange} />
                    )}
                  </TableCell>
                  <TableCell>{t.nextSteps ?? '-'}</TableCell>
                </TableRow>
              ))}
              {data && data.openTasks.length === 0 && (
                <TableRow>
                  <TableCell colSpan={8}>
                    <Typography color="text.secondary">No open Jira.</Typography>
                  </TableCell>
                </TableRow>
              )}
            </TableBody>
          </Table>
        </TableContainer>
      </Section>

      {data && data.movements.length > 0 && (
        <Section title="Status movements" subtitle="Jira that changed phase on this day">
          <Box sx={{ display: 'grid', gap: 1.25 }}>
            {data.movements.map((m, i) => (
              <Box key={i} sx={{ display: 'flex', gap: 1, alignItems: 'center', flexWrap: 'wrap' }}>
                <JiraLink id={m.jiraId} jiraKey={m.jiraKey} title={m.title} />
                <SoftChip text={label(m.from)} color={PHASE_COLORS[asPhase(m.from)] ?? stla.grey500} />
                <ArrowForwardRounded sx={{ fontSize: 16, color: 'text.secondary' }} />
                <SoftChip text={label(m.to)} color={PHASE_COLORS[asPhase(m.to)] ?? stla.grey500} />
                <Typography variant="caption" color="text.secondary">
                  by {m.by ?? 'System'} at {formatTime(m.at)}
                </Typography>
              </Box>
            ))}
          </Box>
        </Section>
      )}
    </>
  )
}
