import {
  Alert,
  Box,
  Button,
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
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { itemApi, jiraApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { DateField, formatDate, formatDateTime, label } from '../../components/ui'

export function TimeTab({ jiraId, canEdit }: { jiraId: number; canEdit: boolean }) {
  const queryClient = useQueryClient()
  const [hours, setHours] = useState('')
  const [workDate, setWorkDate] = useState('')
  const [note, setNote] = useState('')
  const [error, setError] = useState<string | null>(null)

  const entries = useQuery({ queryKey: ['jira', jiraId, 'time'], queryFn: () => itemApi.time(jiraId) })
  const log = useMutation({
    mutationFn: () => itemApi.logTime(jiraId, { hours: Number(hours), workDate: workDate || undefined, note: note || undefined }),
    onSuccess: () => {
      setError(null)
      setHours('')
      setNote('')
      void queryClient.invalidateQueries({ queryKey: ['jira', jiraId] })
    },
    onError: (e) => setError(errorMessage(e)),
  })

  const total = (entries.data ?? []).reduce((sum, e) => sum + e.hours, 0)

  return (
    <Box>
      {canEdit && (
        <Paper sx={{ p: 2, mb: 2, display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
          <TextField label="Hours" type="number" value={hours} onChange={(e) => setHours(e.target.value)} sx={{ width: 120 }} />
          <Box sx={{ width: 180 }}>
            <DateField label="Date (default today)" value={workDate} onChange={setWorkDate} />
          </Box>
          <TextField label="Note" value={note} onChange={(e) => setNote(e.target.value)} sx={{ flex: 1, minWidth: 200 }} />
          <Button variant="contained" disabled={!(Number(hours) > 0) || log.isPending} onClick={() => log.mutate()}>
            Log time
          </Button>
        </Paper>
      )}
      {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
      <Typography variant="body2" sx={{ mb: 1 }}>
        Total logged: <strong>{total}h</strong>
      </Typography>
      <TableContainer component={Paper}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>Date</TableCell>
              <TableCell>Who</TableCell>
              <TableCell align="right">Hours</TableCell>
              <TableCell>Note</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {(entries.data ?? []).map((e) => (
              <TableRow key={e.id}>
                <TableCell>{formatDate(e.workDate)}</TableCell>
                <TableCell>{e.userName}</TableCell>
                <TableCell align="right">{e.hours}</TableCell>
                <TableCell>{e.note ?? '-'}</TableCell>
              </TableRow>
            ))}
            {entries.data?.length === 0 && (
              <TableRow>
                <TableCell colSpan={4}>
                  <Typography color="text.secondary">No time logged yet.</Typography>
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
    </Box>
  )
}

export function HistoryTab({ jiraId }: { jiraId: number }) {
  const audit = useQuery({ queryKey: ['jira', jiraId, 'audit'], queryFn: () => jiraApi.audit(jiraId) })
  return (
    <TableContainer component={Paper}>
      <Table size="small">
        <TableHead>
          <TableRow>
            <TableCell>When</TableCell>
            <TableCell>Who</TableCell>
            <TableCell>Action</TableCell>
            <TableCell>Field</TableCell>
            <TableCell>From</TableCell>
            <TableCell>To</TableCell>
          </TableRow>
        </TableHead>
        <TableBody>
          {(audit.data ?? []).map((a) => (
            <TableRow key={a.id}>
              <TableCell>{formatDateTime(a.createdAt)}</TableCell>
              <TableCell>{a.userName}</TableCell>
              <TableCell>{label(a.action)}</TableCell>
              <TableCell>{a.field ?? '-'}</TableCell>
              <TableCell>{a.oldValue ?? '-'}</TableCell>
              <TableCell>{a.newValue ?? '-'}</TableCell>
            </TableRow>
          ))}
        </TableBody>
      </Table>
    </TableContainer>
  )
}
