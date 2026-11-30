import {
  Alert,
  Box,
  Button,
  Chip,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  IconButton,
  Paper,
  Skeleton,
  Tooltip,
  TextField,
  Typography,
  alpha,
  useTheme,
} from '@mui/material'
import ArrowForwardRounded from '@mui/icons-material/ArrowForwardRounded'
import DeleteOutlined from '@mui/icons-material/DeleteOutlined'
import EditOutlined from '@mui/icons-material/EditOutlined'
import TimelineOutlined from '@mui/icons-material/TimelineOutlined'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { CartesianGrid, Line, LineChart, ResponsiveContainer, Tooltip as ChartTooltip, XAxis, YAxis } from 'recharts'
import { worklogApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import type { Jira, TimelineItem, User, WorklogEntry } from '../../api/types'
import { useToast } from '../../components/Toast'
import { useChartTheme } from '../../components/charts'
import { EmptyState, Section, SoftChip, StatusChip, UserAvatar, label } from '../../components/ui'
import { PHASE_COLORS, stla } from '../../design/colors'
import { formatLongDate, formatShortDate, formatTime, relativeDay } from '../../utils/dates'
import { WorklogForm } from './WorklogForm'

type Kind = TimelineItem['kind']

function Field({ title, children, color }: { title: string; children: ReactNode; color?: string }) {
  return (
    <Box sx={{ mt: 1.25 }}>
      <Typography variant="caption" sx={{ fontWeight: 700, letterSpacing: '0.04em', textTransform: 'uppercase', color: color ?? 'text.secondary' }}>
        {title}
      </Typography>
      <Typography variant="body2" component="div" sx={{ whiteSpace: 'pre-wrap' }}>
        {children}
      </Typography>
    </Box>
  )
}

function UpdateCard({ entry, canEdit, canDelete, onEdit, onDelete }: {
  entry: WorklogEntry
  canEdit: boolean
  canDelete: boolean
  onEdit: () => void
  onDelete: () => void
}) {
  return (
    <Paper sx={{ p: 2 }}>
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25, flexWrap: 'wrap' }}>
        {entry.imported ? (
          <>
            <Chip size="small" color="primary" variant="outlined" label="Imported from tracker" />
            <Typography variant="caption" color="text.secondary">
              imported by {entry.author}
              {entry.edited ? ' - edited' : ''}
            </Typography>
          </>
        ) : (
          <>
            <UserAvatar name={entry.author} size={30} tooltip={false} />
            <Typography variant="subtitle2">{entry.author}</Typography>
            <Chip size="small" variant="outlined" label={label(entry.authorRole)} />
            <Typography variant="caption" color="text.secondary">
              {formatTime(entry.createdAt)}
              {entry.edited ? ' - edited' : ''}
            </Typography>
          </>
        )}
        <Box sx={{ flexGrow: 1 }} />
        {entry.progressPercent !== undefined && entry.progressPercent !== null && (
          <SoftChip text={`Progress ${entry.progressPercent}%`} color={stla.blue} />
        )}
        {canEdit && (
          <Tooltip title="Edit text">
            <IconButton size="small" onClick={onEdit} aria-label="Edit update">
              <EditOutlined fontSize="small" />
            </IconButton>
          </Tooltip>
        )}
        {canDelete && (
          <Tooltip title="Delete update">
            <IconButton size="small" onClick={onDelete} aria-label="Delete update">
              <DeleteOutlined fontSize="small" />
            </IconButton>
          </Tooltip>
        )}
      </Box>
      {entry.completedToday && <Field title="Completed">{entry.completedToday}</Field>}
      {entry.statusNote && <Field title="Status">{entry.statusNote}</Field>}
      {entry.nextSteps && <Field title="Next steps">{entry.nextSteps}</Field>}
      {entry.blockers && (
        <Field title="Blockers" color={stla.tangerine}>
          {entry.blockers}
        </Field>
      )}
      {(entry.testingActivities || entry.testingStatus) && (
        <Field title="Testing">
          {entry.testingStatus && (
            <Box sx={{ mb: 0.5 }}>
              <StatusChip status={entry.testingStatus} />
            </Box>
          )}
          {entry.testingActivities}
        </Field>
      )}
      {entry.validationStatus && (
        <Field title="Business validation">
          <StatusChip status={entry.validationStatus} />
        </Field>
      )}
      {entry.comments && <Field title="Comments">{entry.comments}</Field>}
    </Paper>
  )
}

function EventRow({ item }: { item: TimelineItem }) {
  if (item.kind === 'STATUS_CHANGE') {
    const from = item.fromValue as keyof typeof PHASE_COLORS | undefined
    const to = item.toValue as keyof typeof PHASE_COLORS | undefined
    return (
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap', py: 0.5 }}>
        <Typography variant="body2">Status changed</Typography>
        {from && <SoftChip text={label(from)} color={PHASE_COLORS[from] ?? stla.grey500} />}
        <ArrowForwardRounded sx={{ fontSize: 16, color: 'text.secondary' }} />
        {to && <SoftChip text={label(to)} color={PHASE_COLORS[to] ?? stla.grey500} />}
        <Typography variant="caption" color="text.secondary">
          by {item.user ?? 'System'} - {formatTime(item.at)}
        </Typography>
      </Box>
    )
  }
  return (
    <Box sx={{ py: 0.5 }}>
      <Typography variant="body2" color="text.secondary">
        {item.text}{' '}
        <Typography component="span" variant="caption">
          - {item.user ?? 'System'}, {formatTime(item.at)}
        </Typography>
      </Typography>
    </Box>
  )
}

function EditDialog({ entry, onClose }: { entry: WorklogEntry; onClose: () => void }) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [form, setForm] = useState({
    completedToday: entry.completedToday ?? '',
    statusNote: entry.statusNote ?? '',
    nextSteps: entry.nextSteps ?? '',
    blockers: entry.blockers ?? '',
    testingActivities: entry.testingActivities ?? '',
    comments: entry.comments ?? '',
  })
  const [error, setError] = useState<string | null>(null)
  const save = useMutation({
    mutationFn: () => worklogApi.edit(entry.id, form),
    onSuccess: () => {
      toast('Update saved')
      void queryClient.invalidateQueries({ queryKey: ['jira', entry.jiraId] })
      void queryClient.invalidateQueries({ queryKey: ['jiras'] })
      onClose()
    },
    onError: (e) => setError(errorMessage(e)),
  })
  const field = (key: keyof typeof form, title: string, rows = 2) => (
    <TextField label={title} multiline minRows={rows} value={form[key]} onChange={(e) => setForm({ ...form, [key]: e.target.value })} />
  )
  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="sm">
      <DialogTitle>Edit update from {formatShortDate(entry.entryDate)}</DialogTitle>
      <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
        <Typography variant="body2" color="text.secondary">
          Corrects the wording only. To change progress or statuses, post a new update.
        </Typography>
        {error && <Alert severity="error">{error}</Alert>}
        {field('completedToday', 'Completed')}
        {field('statusNote', 'Current status', 1)}
        {field('nextSteps', 'Next steps')}
        {field('blockers', 'Blockers')}
        {entry.authorRole === 'TESTER' || entry.testingActivities ? field('testingActivities', 'Tester activities') : null}
        {field('comments', 'Comments')}
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" disabled={save.isPending} onClick={() => save.mutate()}>
          Save
        </Button>
      </DialogActions>
    </Dialog>
  )
}

export function TimelineTab({ jira, user }: { jira: Jira; user: User }) {
  const theme = useTheme()
  const chart = useChartTheme()
  const toast = useToast()
  const queryClient = useQueryClient()
  const [show, setShow] = useState<Record<Kind, boolean>>({ UPDATE: true, STATUS_CHANGE: true, EVENT: true })
  const [editing, setEditing] = useState<WorklogEntry | null>(null)

  const timeline = useQuery({ queryKey: ['jira', jira.id, 'timeline'], queryFn: () => worklogApi.timeline(jira.id) })
  const remove = useMutation({
    mutationFn: (id: number) => worklogApi.remove(id),
    onSuccess: () => {
      toast('Update deleted')
      void queryClient.invalidateQueries({ queryKey: ['jira', jira.id] })
      void queryClient.invalidateQueries({ queryKey: ['jiras'] })
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  })

  const items = (timeline.data ?? []).filter((i) => show[i.kind])
  const groups = new Map<string, TimelineItem[]>()
  items.forEach((i) => groups.set(i.date, [...(groups.get(i.date) ?? []), i]))

  // Progress over time, oldest first, from the updates that recorded a percentage.
  const trend = (timeline.data ?? [])
    .filter((i) => i.kind === 'UPDATE' && i.update?.progressPercent !== undefined && i.update?.progressPercent !== null)
    .map((i) => ({ date: i.date, label: formatShortDate(i.date), progress: i.update?.progressPercent ?? 0 }))
    .reverse()

  const dotColor = (kind: Kind) =>
    kind === 'UPDATE' ? theme.palette.primary.main : kind === 'STATUS_CHANGE' ? stla.orange : theme.palette.text.disabled

  return (
    <Box>
      {user.role !== 'VIEWER' && <WorklogForm jira={jira} role={user.role} />}

      {trend.length >= 2 && (
        <Section title="Progress over time" sx={{ mb: 3 }}>
          <Box sx={{ height: 150 }}>
            <ResponsiveContainer>
              <LineChart data={trend} margin={{ top: 8, right: 16, bottom: 0, left: 0 }}>
                <CartesianGrid strokeDasharray="3 3" stroke={chart.grid} />
                <XAxis dataKey="label" tick={chart.tick} axisLine={false} tickLine={false} />
                <YAxis domain={[0, 100]} tick={chart.tick} unit="%" width={44} axisLine={false} tickLine={false} />
                <ChartTooltip {...chart.tooltip} formatter={(value) => [`${value}%`, 'Progress']} />
                <Line type="monotone" dataKey="progress" stroke={theme.palette.primary.main} strokeWidth={2.5} dot={{ r: 3 }} />
              </LineChart>
            </ResponsiveContainer>
          </Box>
        </Section>
      )}

      <Box sx={{ display: 'flex', gap: 1, mb: 2, alignItems: 'center', flexWrap: 'wrap' }}>
        <Typography variant="subtitle1" sx={{ mr: 1 }}>
          Timeline
        </Typography>
        {(
          [
            ['UPDATE', 'Updates'],
            ['STATUS_CHANGE', 'Status changes'],
            ['EVENT', 'Other events'],
          ] as const
        ).map(([kind, title]) => (
          <Chip
            key={kind}
            label={title}
            color={show[kind] ? 'primary' : 'default'}
            variant={show[kind] ? 'filled' : 'outlined'}
            onClick={() => setShow({ ...show, [kind]: !show[kind] })}
          />
        ))}
      </Box>

      {timeline.error && <Alert severity="error">{errorMessage(timeline.error)}</Alert>}
      {timeline.isLoading && <Skeleton variant="rounded" height={160} />}
      {!timeline.isLoading && items.length === 0 && (
        <Paper>
          <EmptyState
            icon={<TimelineOutlined />}
            title="Nothing on the timeline yet"
            description="Daily updates, status changes and key events for this Jira will appear here, grouped by date."
          />
        </Paper>
      )}

      {[...groups.entries()].map(([date, dayItems]) => (
        <Box key={date} sx={{ mb: 3 }}>
          <Typography variant="overline" color="text.secondary" sx={{ fontWeight: 700 }}>
            {relativeDay(date) ? `${relativeDay(date)} - ` : ''}
            {formatLongDate(date)}
          </Typography>
          <Box
            sx={{
              position: 'relative',
              ml: 1,
              pl: 3.5,
              mt: 1,
              borderLeft: `2px solid ${alpha(theme.palette.text.secondary, 0.25)}`,
              display: 'grid',
              gap: 1.5,
            }}
          >
            {dayItems.map((item, index) => (
              <Box key={`${item.kind}-${item.at}-${index}`} sx={{ position: 'relative' }}>
                <Box
                  sx={{
                    position: 'absolute',
                    left: -33.5,
                    top: item.kind === 'UPDATE' ? 20 : 11,
                    width: 11,
                    height: 11,
                    borderRadius: '50%',
                    bgcolor: dotColor(item.kind),
                    border: `2px solid ${theme.palette.background.default}`,
                  }}
                />
                {item.kind === 'UPDATE' && item.update ? (
                  <UpdateCard
                    entry={item.update}
                    canEdit={user.role === 'ADMIN' || item.update.authorId === user.id}
                    canDelete={user.role === 'ADMIN'}
                    onEdit={() => setEditing(item.update ?? null)}
                    onDelete={() => {
                      if (item.update && window.confirm('Delete this update? This cannot be undone.')) remove.mutate(item.update.id)
                    }}
                  />
                ) : (
                  <EventRow item={item} />
                )}
              </Box>
            ))}
          </Box>
        </Box>
      ))}
      {editing && <EditDialog entry={editing} onClose={() => setEditing(null)} />}
    </Box>
  )
}
