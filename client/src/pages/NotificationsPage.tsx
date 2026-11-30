import {
  Alert,
  Button,
  Chip,
  CircularProgress,
  List,
  ListItem,
  ListItemButton,
  ListItemText,
  Paper,
} from '@mui/material'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useNavigate } from 'react-router-dom'
import { notificationApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { PageHeader, formatDateTime, label } from '../components/ui'

export function NotificationsPage() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const { data, isLoading, error } = useQuery({ queryKey: ['notifications', 'list'], queryFn: notificationApi.list })

  const refresh = () => queryClient.invalidateQueries({ queryKey: ['notifications'] })
  const markRead = useMutation({ mutationFn: notificationApi.markRead, onSuccess: refresh })
  const markAll = useMutation({ mutationFn: notificationApi.markAllRead, onSuccess: refresh })

  return (
    <>
      <PageHeader
        title="Notifications"
        actions={
          <Button variant="outlined" onClick={() => markAll.mutate()} disabled={!data?.some((n) => !n.read)}>
            Mark all as read
          </Button>
        }
      />
      {isLoading && <CircularProgress />}
      {error && <Alert severity="error">{errorMessage(error)}</Alert>}
      {data && (
        <Paper>
          <List disablePadding>
            {data.map((n) => (
              <ListItem key={n.id} disablePadding divider sx={{ bgcolor: n.read ? undefined : 'action.hover' }}>
                <ListItemButton
                  onClick={() => {
                    if (!n.read) markRead.mutate(n.id)
                  }}
                >
                  <ListItemText
                    primary={n.message}
                    secondary={`${formatDateTime(n.createdAt)}${n.jiraKey ? ` - ${n.jiraKey}` : ''}`}
                    slotProps={{ primary: { sx: { fontWeight: n.read ? 400 : 600 } } }}
                  />
                  <Chip size="small" label={label(n.type)} />
                </ListItemButton>
              </ListItem>
            ))}
            {data.length === 0 && <ListItem>You have no notifications.</ListItem>}
          </List>
        </Paper>
      )}
      <Button sx={{ mt: 2 }} onClick={() => navigate('/jiras')}>
        Go to Jira list
      </Button>
    </>
  )
}
