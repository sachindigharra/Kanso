import {
  Alert,
  Box,
  Button,
  Checkbox,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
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
import { projectApi, userApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { ROLES, type Role } from '../api/types'
import { EnumSelect, PageHeader, label } from '../components/ui'
import { useToast } from '../components/Toast'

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
        {error && <Alert severity="error">{error}</Alert>}
        <TextField label="Name" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} required />
        <TextField label="Email" type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} required />
        <TextField
          label="Temporary password"
          type="password"
          helperText="At least 8 characters"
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
  const [dialog, setDialog] = useState(false)
  const [projectName, setProjectName] = useState('')
  const [projectDescription, setProjectDescription] = useState('')

  const users = useQuery({ queryKey: ['users', 'all'], queryFn: () => userApi.list(true) })
  const projects = useQuery({ queryKey: ['projects'], queryFn: projectApi.list })

  const update = useMutation({
    mutationFn: ({ id, body }: { id: number; body: { role?: Role; active?: boolean } }) => userApi.update(id, body),
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: ['users'] }),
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

  return (
    <>
      <PageHeader
        title="Team & projects"
        actions={
          <Button variant="contained" onClick={() => setDialog(true)}>
            New team member
          </Button>
        }
      />
      {users.error && <Alert severity="error">{errorMessage(users.error)}</Alert>}
      <TableContainer component={Paper} sx={{ mb: 4 }}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>Name</TableCell>
              <TableCell>Email</TableCell>
              <TableCell sx={{ width: 220 }}>Role</TableCell>
              <TableCell align="center">Active</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {(users.data ?? []).map((u) => (
              <TableRow key={u.id} hover>
                <TableCell>{u.name}</TableCell>
                <TableCell>{u.email}</TableCell>
                <TableCell>
                  <EnumSelect label="Role" value={u.role} options={ROLES} onChange={(role) => update.mutate({ id: u.id, body: { role } })} />
                </TableCell>
                <TableCell align="center">
                  <Checkbox
                    checked={u.active}
                    onChange={(e) => update.mutate({ id: u.id, body: { active: e.target.checked } })}
                    slotProps={{ input: { 'aria-label': `${u.name} active` } }}
                  />
                </TableCell>
              </TableRow>
            ))}
          </TableBody>
        </Table>
      </TableContainer>

      <Typography variant="h6" gutterBottom>
        Projects
      </Typography>
      <Grid container spacing={2}>
        <Grid size={{ xs: 12, md: 6 }}>
          <TableContainer component={Paper}>
            <Table size="small">
              <TableBody>
                {(projects.data ?? []).map((p) => (
                  <TableRow key={p.id}>
                    <TableCell>{p.name}</TableCell>
                    <TableCell>{p.description ?? '-'}</TableCell>
                  </TableRow>
                ))}
                {projects.data?.length === 0 && (
                  <TableRow>
                    <TableCell>No projects yet - create one to start adding Jira.</TableCell>
                  </TableRow>
                )}
              </TableBody>
            </Table>
          </TableContainer>
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Paper sx={{ p: 2, display: 'grid', gap: 2 }}>
            <Typography variant="subtitle2">Add project</Typography>
            <TextField label="Name" value={projectName} onChange={(e) => setProjectName(e.target.value)} />
            <TextField label="Description" value={projectDescription} onChange={(e) => setProjectDescription(e.target.value)} />
            <Box>
              <Button variant="contained" disabled={!projectName.trim() || createProject.isPending} onClick={() => createProject.mutate()}>
                Add project
              </Button>
            </Box>
          </Paper>
        </Grid>
      </Grid>
      <NewUserDialog open={dialog} onClose={() => setDialog(false)} />
      <Typography variant="caption" color="text.secondary" sx={{ display: 'block', mt: 2 }}>
        Roles: {ROLES.map(label).join(', ')}
      </Typography>
    </>
  )
}
