import {
  Alert,
  Button,
  Dialog,
  DialogActions,
  DialogContent,
  DialogTitle,
  Grid,
  MenuItem,
  TextField,
} from '@mui/material'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { jiraApi, projectApi, userApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import {
  COMPLEXITIES,
  JIRA_TYPES,
  PRIORITIES,
  type Complexity,
  type Jira,
  type JiraType,
  type Priority,
  type Role,
} from '../../api/types'
import { DateField, EnumSelect, toNumber } from '../../components/ui'
import { useToast } from '../../components/Toast'

interface FormState {
  jiraKey: string
  title: string
  description: string
  type: JiraType
  priority: Priority
  complexity: Complexity
  sprint: string
  releaseName: string
  clientName: string
  businessInfo: string
  estimationHours: string
  storyPoints: string
  projectId: string
  dueDate: string
  baId: string
  developerId: string
  testerId: string
}

function initialState(jira?: Jira): FormState {
  return {
    jiraKey: jira?.jiraKey ?? '',
    title: jira?.title ?? '',
    description: jira?.description ?? '',
    type: jira?.type ?? 'FEATURE',
    priority: jira?.priority ?? 'MEDIUM',
    complexity: jira?.complexity ?? 'MEDIUM',
    sprint: jira?.sprint ?? '',
    releaseName: jira?.releaseName ?? '',
    clientName: jira?.clientName ?? '',
    businessInfo: jira?.businessInfo ?? '',
    estimationHours: jira?.estimationHours?.toString() ?? '',
    storyPoints: jira?.storyPoints?.toString() ?? '',
    projectId: jira?.project.id.toString() ?? '',
    dueDate: jira?.dueDate ?? '',
    baId: jira?.assignedBa?.id.toString() ?? '',
    developerId: jira?.assignedDeveloper?.id.toString() ?? '',
    testerId: jira?.assignedTester?.id.toString() ?? '',
  }
}

interface Props {
  open: boolean
  onClose: () => void
  /** When provided the dialog edits this Jira, otherwise it creates a new one. */
  jira?: Jira
  defaultMonth?: string
}

export function JiraFormDialog(props: Props) {
  // Remount on open so the form always starts from the current Jira values.
  return props.open ? <JiraForm {...props} /> : null
}

function JiraForm({ onClose, jira, defaultMonth }: Props) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [form, setForm] = useState(() => initialState(jira))
  const [error, setError] = useState<string | null>(null)

  const projects = useQuery({ queryKey: ['projects'], queryFn: projectApi.list })
  const users = useQuery({ queryKey: ['users'], queryFn: () => userApi.list() })

  const set = <K extends keyof FormState>(key: K, value: FormState[K]) => setForm((f) => ({ ...f, [key]: value }))
  const byRole = (role: Role) => (users.data ?? []).filter((u) => u.role === role)

  const save = useMutation({
    mutationFn: async () => {
      const body = {
        jiraKey: form.jiraKey.trim(),
        title: form.title.trim(),
        description: form.description || undefined,
        type: form.type,
        priority: form.priority,
        complexity: form.complexity,
        sprint: form.sprint || undefined,
        releaseName: form.releaseName || undefined,
        clientName: form.clientName || undefined,
        businessInfo: form.businessInfo || undefined,
        estimationHours: toNumber(form.estimationHours),
        storyPoints: toNumber(form.storyPoints),
        projectId: Number(form.projectId),
        dueDate: form.dueDate || undefined,
      }
      const assignment = {
        baId: form.baId ? Number(form.baId) : null,
        developerId: form.developerId ? Number(form.developerId) : null,
        testerId: form.testerId ? Number(form.testerId) : null,
      }
      if (jira) {
        await jiraApi.update(jira.id, body)
        return jiraApi.assign(jira.id, assignment)
      }
      return jiraApi.create({
        ...body,
        month: defaultMonth || undefined,
        assignedBaId: assignment.baId ?? undefined,
        assignedDeveloperId: assignment.developerId ?? undefined,
        assignedTesterId: assignment.testerId ?? undefined,
      })
    },
    onSuccess: (saved) => {
      toast(jira ? `${saved.jiraKey} updated` : `${saved.jiraKey} created`)
      void queryClient.invalidateQueries()
      onClose()
    },
    onError: (e) => setError(errorMessage(e)),
  })

  const valid = form.jiraKey.trim() !== '' && form.title.trim() !== '' && form.projectId !== ''

  return (
    <Dialog open onClose={onClose} fullWidth maxWidth="md">
      <DialogTitle>{jira ? `Edit ${jira.jiraKey}` : 'New Jira'}</DialogTitle>
      <DialogContent>
        <Grid container spacing={2} sx={{ pt: 1 }}>
          {error && (
            <Grid size={12}>
              <Alert severity="error">{error}</Alert>
            </Grid>
          )}
          <Grid size={{ xs: 12, sm: 4 }}>
            <TextField label="Jira ID" value={form.jiraKey} disabled={!!jira} onChange={(e) => set('jiraKey', e.target.value)} required />
          </Grid>
          <Grid size={{ xs: 12, sm: 8 }}>
            <TextField label="Title" value={form.title} onChange={(e) => set('title', e.target.value)} required />
          </Grid>
          <Grid size={{ xs: 12, sm: 4 }}>
            <TextField select label="Project" value={form.projectId} onChange={(e) => set('projectId', e.target.value)} required>
              {(projects.data ?? []).map((p) => (
                <MenuItem key={p.id} value={p.id.toString()}>
                  {p.name}
                </MenuItem>
              ))}
            </TextField>
          </Grid>
          <Grid size={{ xs: 12, sm: 4 }}>
            <EnumSelect label="Type" value={form.type} options={JIRA_TYPES} onChange={(v) => set('type', v)} />
          </Grid>
          <Grid size={{ xs: 12, sm: 4 }}>
            <EnumSelect label="Priority" value={form.priority} options={PRIORITIES} onChange={(v) => set('priority', v)} />
          </Grid>
          <Grid size={{ xs: 12, sm: 4 }}>
            <EnumSelect label="Complexity" value={form.complexity} options={COMPLEXITIES} onChange={(v) => set('complexity', v)} />
          </Grid>
          <Grid size={{ xs: 6, sm: 4 }}>
            <TextField label="Story points" type="number" value={form.storyPoints} onChange={(e) => set('storyPoints', e.target.value)} />
          </Grid>
          <Grid size={{ xs: 6, sm: 4 }}>
            <TextField label="Estimation (hours)" type="number" value={form.estimationHours} onChange={(e) => set('estimationHours', e.target.value)} />
          </Grid>
          <Grid size={{ xs: 12, sm: 4 }}>
            <TextField label="Sprint" value={form.sprint} onChange={(e) => set('sprint', e.target.value)} />
          </Grid>
          <Grid size={{ xs: 12, sm: 4 }}>
            <TextField label="Release" value={form.releaseName} onChange={(e) => set('releaseName', e.target.value)} />
          </Grid>
          <Grid size={{ xs: 12, sm: 4 }}>
            <TextField label="Client" value={form.clientName} onChange={(e) => set('clientName', e.target.value)} />
          </Grid>
          <Grid size={{ xs: 12, sm: 4 }}>
            <DateField label="Due date" value={form.dueDate} onChange={(v) => set('dueDate', v)} />
          </Grid>
          <Grid size={12}>
            <TextField label="Description" multiline minRows={2} value={form.description} onChange={(e) => set('description', e.target.value)} />
          </Grid>
          <Grid size={12}>
            <TextField label="Business information" multiline minRows={2} value={form.businessInfo} onChange={(e) => set('businessInfo', e.target.value)} />
          </Grid>
          {(
            [
              ['Business analyst', 'baId', 'BUSINESS_ANALYST'],
              ['Developer', 'developerId', 'DEVELOPER'],
              ['Tester', 'testerId', 'TESTER'],
            ] as const
          ).map(([title, key, role]) => (
            <Grid key={key} size={{ xs: 12, sm: 4 }}>
              <TextField select label={title} value={form[key]} onChange={(e) => set(key, e.target.value)}>
                <MenuItem value="">Unassigned</MenuItem>
                {byRole(role).map((u) => (
                  <MenuItem key={u.id} value={u.id.toString()}>
                    {u.name}
                  </MenuItem>
                ))}
              </TextField>
            </Grid>
          ))}
        </Grid>
      </DialogContent>
      <DialogActions>
        <Button onClick={onClose}>Cancel</Button>
        <Button variant="contained" disabled={!valid || save.isPending} onClick={() => save.mutate()}>
          {jira ? 'Save' : 'Create'}
        </Button>
      </DialogActions>
    </Dialog>
  )
}
