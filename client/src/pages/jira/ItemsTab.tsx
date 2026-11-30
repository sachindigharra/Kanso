import { Alert, Box, Button, Chip, List, ListItem, ListItemText, TextField, Typography } from '@mui/material'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { itemApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { formatDateTime } from '../../components/ui'
import { useToast } from '../../components/Toast'

interface Props {
  jiraId: number
  kind: 'openPoints' | 'blockers'
  canEdit: boolean
}

const TEXT = {
  openPoints: { title: 'open point', add: itemApi.addOpenPoint, list: itemApi.openPoints, resolve: itemApi.resolveOpenPoint },
  blockers: { title: 'blocker', add: itemApi.addBlocker, list: itemApi.blockers, resolve: itemApi.resolveBlocker },
} as const

/** Shared list for open points and blockers; both have the same open/resolved lifecycle. */
export function ItemsTab({ jiraId, kind, canEdit }: Props) {
  const text = TEXT[kind]
  const toast = useToast()
  const queryClient = useQueryClient()
  const [description, setDescription] = useState('')
  const key = ['jira', jiraId, kind]

  const items = useQuery({ queryKey: key, queryFn: () => text.list(jiraId) })

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: key })
    void queryClient.invalidateQueries({ queryKey: ['jira', jiraId] })
    void queryClient.invalidateQueries({ queryKey: ['jiras'] })
  }
  const add = useMutation({
    mutationFn: () => text.add(jiraId, description.trim()),
    onSuccess: () => {
      setDescription('')
      refresh()
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  })
  const resolve = useMutation({
    mutationFn: (id: number) => text.resolve(jiraId, id),
    onSuccess: refresh,
    onError: (e) => toast(errorMessage(e), 'error'),
  })

  return (
    <Box>
      {canEdit && (
        <Box sx={{ display: 'flex', gap: 1, mb: 2 }}>
          <TextField label={`Add ${text.title}`} value={description} onChange={(e) => setDescription(e.target.value)} />
          <Button variant="contained" disabled={!description.trim() || add.isPending} onClick={() => add.mutate()}>
            Add
          </Button>
        </Box>
      )}
      {items.error && <Alert severity="error">{errorMessage(items.error)}</Alert>}
      <List disablePadding>
        {(items.data ?? []).map((item) => (
          <ListItem
            key={item.id}
            divider
            secondaryAction={
              item.status === 'OPEN' && canEdit ? (
                <Button size="small" onClick={() => resolve.mutate(item.id)}>
                  Resolve
                </Button>
              ) : undefined
            }
          >
            <ListItemText
              primary={item.description}
              secondary={`Raised by ${item.raisedBy ?? 'unknown'} on ${formatDateTime(item.createdAt)} · ${item.ageDays} day(s)${
                item.resolvedAt ? ` · resolved by ${item.resolvedBy} on ${formatDateTime(item.resolvedAt)}` : ''
              }`}
            />
            <Chip size="small" label={item.status === 'OPEN' ? 'Open' : 'Resolved'} color={item.status === 'OPEN' ? 'warning' : 'success'} sx={{ mr: 8 }} />
          </ListItem>
        ))}
      </List>
      {items.data?.length === 0 && <Typography color="text.secondary">No {text.title}s recorded.</Typography>}
    </Box>
  )
}
