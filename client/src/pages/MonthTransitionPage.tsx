import { Alert, Box, Button, MenuItem, Paper, TextField, Typography } from '@mui/material'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { jiraApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { PageHeader } from '../components/ui'
import { useToast } from '../components/Toast'

function currentMonth(offset = 0) {
  const d = new Date()
  d.setMonth(d.getMonth() + offset, 1)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}`
}

export function MonthTransitionPage() {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [from, setFrom] = useState(currentMonth())
  const [to, setTo] = useState(currentMonth(1))
  const [error, setError] = useState<string | null>(null)

  const months = Array.from({ length: 13 }, (_, i) => currentMonth(i - 6))

  const move = useMutation({
    mutationFn: () => jiraApi.carryForward(from, to),
    onSuccess: (result) => {
      setError(null)
      toast(`${result.carriedForward} open Jira moved from ${result.fromMonth} to ${result.toMonth}`)
      void queryClient.invalidateQueries()
    },
    onError: (e) => setError(errorMessage(e)),
  })

  return (
    <>
      <PageHeader title="Month transition" />
      <Paper sx={{ p: 3, maxWidth: 560, display: 'grid', gap: 2 }}>
        <Typography variant="body2" color="text.secondary">
          Moves every Jira that is not yet deployed or closed from one month to the next. Owners, status, progress,
          open points and history are kept; each move is written to the audit trail.
        </Typography>
        {error && <Alert severity="error">{error}</Alert>}
        <Box sx={{ display: 'flex', gap: 2 }}>
          <TextField select label="From month" value={from} onChange={(e) => setFrom(e.target.value)}>
            {months.map((m) => (
              <MenuItem key={m} value={m}>
                {m}
              </MenuItem>
            ))}
          </TextField>
          <TextField select label="To month" value={to} onChange={(e) => setTo(e.target.value)}>
            {months.map((m) => (
              <MenuItem key={m} value={m}>
                {m}
              </MenuItem>
            ))}
          </TextField>
        </Box>
        <Button
          variant="contained"
          disabled={move.isPending || from === to}
          onClick={() => {
            if (window.confirm(`Carry all open Jira from ${from} to ${to}?`)) move.mutate()
          }}
        >
          Carry forward open Jira
        </Button>
      </Paper>
    </>
  )
}
