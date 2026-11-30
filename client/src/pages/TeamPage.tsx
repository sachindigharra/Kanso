import {
  Alert,
  Box,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  Paper,
  Skeleton,
  Tab,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  Tabs,
  TextField,
  Typography,
} from '@mui/material'
import GroupAddOutlined from '@mui/icons-material/GroupAddOutlined'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { projectApi, userApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { ROLES, type Role, type User, type UserStatus } from '../api/types'
import { useToast } from '../components/Toast'
import { EmptyState, EnumSelect, PageHeader, Section, StatusChip, UserAvatar, formatDate } from '../components/ui'
import { stla } from '../design/colors'
import { useAppSelector } from '../store/store'

type Filter = 'pending' | 'active' | 'inactive' | 'all'

const STATUS_COLOR: Record<UserStatus, string> = { PENDING: stla.orange, ACTIVE: stla.mint, INACTIVE: stla.grey500 }

function NewUserDialog({ open, onClose }: { open: boolean; onClose: () => void }) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [form, setForm] = useState({ name: '', email: '', password: '', role: 'DEVELOPER' as Role })
  const [error, setError] = useState<string | null>(null)

  const create = useMutation({
    mutationFn: () => userApi.create(form),
    onSuccess: () => {
      toast('User created')
      void queryClient.invalidateQueries({ queryKey: ['users'] })
      setForm({ name: '', email: '', password: '', role: 'DEVELOPER' })
      setError(null)
      onClose()
    },
    onError: (e) => setError(errorMessage(e)),
  })

  return (
    <Dialog open={open} onClose={onClose} fullWidth maxWidth="xs">
      <DialogTitle>New team member</DialogTitle>
      <DialogContent sx={{ display: 'grid', gap: 2, pt: '8px !important' }}>
        <Typography variant="body2" color="text.secondary">
          Accounts created here are active immediately. People can also sign up themselves and wait for your approval.
        </Typography>
        {error && <Alert severity="error">{error}</Alert>}
        <TextField label="Name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required />
        <TextField label="Email" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required />
        <TextField
          label="Temporary password"
          type="password"
          helperText="8 to 72 characters"
          value={form.password}
          onChange={(e) => setForm({ ...form, password: e.target.value })}
          required
        />
        <EnumSelect label="Role" value={form.role} options={ROLES} onChange={(role) => setForm({ ...form, role })} />
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" onClick={() => create.mutate()} disabled={create.isPending}>
          Create
        </Button>
      </DialogActions>
    </Dialog>
  )
}

export function TeamPage() {
  const toast = useToast()
  const queryClient = useQueryClient()
  const me = useAppSelector((s) => s.auth.user)
  const [selected, setSelected] = useState<Filter | null>(null)
  const [dialog, setDialog] = useState(false)
  const [projectName, setProjectName] = useState('')
  const [projectDescription, setProjectDescription] = useState('')

  const users = useQuery({ queryKey: ['users', 'all'], queryFn: () => userApi.list(true) })
  const projects = useQuery({ queryKey: ['projects'], queryFn: projectApi.list })

  const all = users.data ?? []
  const count = (status: UserStatus) => all.filter((u) => u.status === status).length
  const pending = count('PENDING')
  // Open on the approval queue when there is something to approve.
  const filter: Filter = selected ?? (pending > 0 ? 'pending' : 'all')
  const shown = all.filter((u) => filter === 'all' || u.status === filter.toUpperCase())

  const refresh = () => void queryClient.invalidateQueries({ queryKey: ['users'] })
  const update = useMutation({
    mutationFn: ({ id, body }: { id: number; body: { role?: Role; status?: UserStatus } }) => userApi.update(id, body),
    onSuccess: (user) => {
      toast(`${user.name} updated`)
      refresh()
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  })
  const reject = useMutation({
    mutationFn: (id: number) => userApi.reject(id),
    onSuccess: () => {
      toast('Registration rejected')
      refresh()
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  })
  const createProject = useMutation({
    mutationFn: () => projectApi.create({ name: projectName, description: projectDescription || undefined }),
    onSuccess: () => {
      toast('Project created')
      setProjectName('')
      setProjectDescription('')
      void queryClient.invalidateQueries({ queryKey: ['projects'] })
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  })

  function actions(u: User) {
    const self = me?.id === u.id
    if (u.status === 'PENDING') {
      return (
        <Box sx={{ display: 'flex', gap: 1, justifyContent: 'flex-end' }}>
          <Button size="small" variant="contained" onClick={() => update.mutate({ id: u.id, body: { status: 'ACTIVE' } })}>
            Approve
          </Button>
          <Button
            size="small"
            color="error"
            onClick={() => {
              if (window.confirm(`Reject the registration of ${u.name}? The request will be deleted.`)) reject.mutate(u.id)
            }}
          >
            Reject
          </Button>
        </Box>
      )
    }
    return (
      <Box sx={{ display: 'flex', justifyContent: 'flex-end' }}>
        {u.status === 'ACTIVE' ? (
          <Button size="small" color="inherit" disabled={self} onClick={() => update.mutate({ id: u.id, body: { status: 'INACTIVE' } })}>
            Deactivate
          </Button>
        ) : (
          <Button size="small" onClick={() => update.mutate({ id: u.id, body: { status: 'ACTIVE' } })}>
            Reactivate
          </Button>
        )}
      </Box>
    )
  }

  return (
    <>
      <PageHeader
        title="Users & projects"
        subtitle="Approve sign-ups, assign roles and switch accounts on or off"
        actions={
          <Button variant="contained" startIcon={<GroupAddOutlined />} onClick={() => setDialog(true)}>
            New team member
          </Button>
        }
      />
      {users.error && <Alert severity="error">{errorMessage(users.error)}</Alert>}

      {pending > 0 && filter !== 'pending' && (
        <Alert severity="info" sx={{ mb: 2 }} action={<Button color="inherit" size="small" onClick={() => setSelected('pending')}>Review</Button>}>
          {pending} registration{pending > 1 ? 's are' : ' is'} waiting for approval.
        </Alert>
      )}

      <Tabs value={filter} onChange={(_, v: Filter) => setSelected(v)} sx={{ mb: 2, borderBottom: 1, borderColor: 'divider' }}>
        <Tab value="pending" label={`Pending approval (${pending})`} />
        <Tab value="active" label={`Active (${count('ACTIVE')})`} />
        <Tab value="inactive" label={`Inactive (${count('INACTIVE')})`} />
        <Tab value="all" label={`All (${all.length})`} />
      </Tabs>

      <Paper sx={{ mb: 4, overflow: 'hidden' }}>
        <TableContainer>
          <Table size="small">
            <TableHead>
              <TableRow>
                <TableCell>User</TableCell>
                <TableCell>Joined</TableCell>
                <TableCell sx={{ width: 230 }}>Role</TableCell>
                <TableCell>Status</TableCell>
                <TableCell align="right">Actions</TableCell>
              </TableRow>
            </TableHead>
            <TableBody>
              {users.isLoading &&
                [0, 1, 2].map((i) => (
                  <TableRow key={i}>
                    <TableCell colSpan={5}>
                      <Skeleton variant="text" />
                    </TableCell>
                  </TableRow>
                ))}
              {shown.map((u) => (
                <TableRow key={u.id} hover>
                  <TableCell>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
                      <UserAvatar name={u.name} size={34} tooltip={false} />
                      <Box>
                        <Typography variant="body2" sx={{ fontWeight: 600 }}>
                          {u.name}
                          {me?.id === u.id ? ' (you)' : ''}
                        </Typography>
                        <Typography variant="caption" color="text.secondary">
                          {u.email}
                        </Typography>
                      </Box>
                    </Box>
                  </TableCell>
                  <TableCell>{formatDate(u.createdAt)}</TableCell>
                  <TableCell>
                    <EnumSelect
                      label="Role"
                      value={u.role}
                      options={ROLES}
                      disabled={me?.id === u.id}
                      onChange={(role) => update.mutate({ id: u.id, body: { role } })}
                    />
                  </TableCell>
                  <TableCell>
                    <StatusChip status={u.status} color={STATUS_COLOR[u.status]} />
                  </TableCell>
                  <TableCell>{actions(u)}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </TableContainer>
        {!users.isLoading && shown.length === 0 && (
          <EmptyState
            icon={<GroupAddOutlined />}
            title={filter === 'pending' ? 'No registrations are waiting' : 'No users in this view'}
            description={filter === 'pending' ? 'New sign-ups appear here for approval. They start as read-only Viewers.' : undefined}
          />
        )}
      </Paper>

      <Typography variant="h6" gutterBottom>
        Projects
      </Typography>
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper>
            <Table size="small">
              <TableBody>
                {(projects.data ?? []).map((p) => (
                  <TableRow key={p.id}>
                    <TableCell sx={{ fontWeight: 600 }}>{p.name}</TableCell>
                    <TableCell>{p.description ?? '-'}</TableCell>
                  </TableRow>
                ))}
                {projects.data?.length === 0 && (
                  <TableRow>
                    <TableCell>No projects yet. Create one to start adding Jira.</TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </Paper>
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Section title="Add project">
            <Box sx={{ display: 'grid', gap: 2 }}>
              <TextField label="Name" value={projectName} onChange={(e) => setProjectName(e.target.value)} />
              <TextField label="Description" value={projectDescription} onChange={(e) => setProjectDescription(e.target.value)} />
              <Box>
                <Button variant="contained" disabled={!projectName.trim() || createProject.isPending} onClick={() => createProject.mutate()}>
                  Add project
                </Button>
              </Box>
            </Box>
          </Section>
        </Grid>
      </Grid>
      <NewUserDialog open={dialog} onClose={() => setDialog(false)} />
    </>
  )
}
