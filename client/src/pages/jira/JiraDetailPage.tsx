import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Grid,
  MenuItem,
  Paper,
  Step,
  StepLabel,
  Stepper,
  Tab,
  Tabs,
  TextField,
  Typography,
} from '@mui/material'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { useParams } from 'react-router-dom'
import { jiraApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { PHASES, type Jira, type Phase, type Role, type User } from '../../api/types'
import { can } from '../../auth/permissions'
import { PageHeader, PhaseChip, PriorityChip, formatDate, label } from '../../components/ui'
import { useToast } from '../../components/Toast'
import { useAppSelector } from '../../store/store'
import { DocumentsTab } from './DocumentsTab'
import { HistoryTab, TimeTab } from './ExtraTabs'
import { ItemsTab } from './ItemsTab'
import { JiraFormDialog } from './JiraFormDialog'
import { DesignSection, DevelopmentSection, TestingSection } from './SectionForms'

const PHASE_OWNER: Partial<Record<Phase, Role>> = {
  DESIGN: 'BUSINESS_ANALYST',
  DEVELOPMENT: 'DEVELOPER',
  TESTING: 'TESTER',
  UAT: 'TESTER',
}

function isAssigned(user: User, jira: Jira, role: Role) {
  const assigned = { BUSINESS_ANALYST: jira.assignedBa, DEVELOPER: jira.assignedDeveloper, TESTER: jira.assignedTester }[
    role as 'BUSINESS_ANALYST' | 'DEVELOPER' | 'TESTER'
  ]
  return assigned?.id === user.id
}

function Field({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Grid size={{ xs: 6, md: 3 }}>
      <Typography variant="caption" color="text.secondary">
        {title}
      </Typography>
      <Typography variant="body2">{children || '-'}</Typography>
    </Grid>
  )
}

export function JiraDetailPage() {
  const id = Number(useParams().id)
  const toast = useToast()
  const queryClient = useQueryClient()
  const user = useAppSelector((s) => s.auth.user)
  const [tab, setTab] = useState('overview')
  const [editing, setEditing] = useState(false)
  const [target, setTarget] = useState<Phase | ''>('')

  const jiraQuery = useQuery({ queryKey: ['jira', id], queryFn: () => jiraApi.get(id) })
  const jira = jiraQuery.data

  const setJira = (updated: Jira) => queryClient.setQueryData(['jira', id], updated)

  const transition = useMutation({
    mutationFn: (phase: Phase) => jiraApi.transition(id, phase),
    onSuccess: (updated) => {
      setJira(updated)
      setTarget('')
      toast(`Moved to ${label(updated.phase)}`)
      void queryClient.invalidateQueries({ queryKey: ['jiras'] })
      void queryClient.invalidateQueries({ queryKey: ['jira', id] })
    },
    onError: (e) => toast(errorMessage(e), 'error'),
  })

  if (jiraQuery.isLoading) return <CircularProgress />
  if (jiraQuery.error || !jira || !user) return <Alert severity="error">{errorMessage(jiraQuery.error)}</Alert>

  const admin = user.role === 'ADMIN'
  const index = PHASES.indexOf(jira.phase)
  const next = PHASES[index + 1]
  const owner = PHASE_OWNER[jira.phase]
  const canAdvance = !!next && (admin || (!!owner && user.role === owner && isAssigned(user, jira, owner)))

  const canDesign = admin || (user.role === 'BUSINESS_ANALYST' && isAssigned(user, jira, 'BUSINESS_ANALYST'))
  const canDevelop = admin || (user.role === 'DEVELOPER' && isAssigned(user, jira, 'DEVELOPER'))
  const canTest = admin || (user.role === 'TESTER' && isAssigned(user, jira, 'TESTER'))

  return (
    <>
      <PageHeader
        title={`${jira.jiraKey} - ${jira.title}`}
        actions={
          can.manage(user.role) && (
            <Button variant="outlined" onClick={() => setEditing(true)}>
              Edit / assign
            </Button>
          )
        }
      />
      <Box sx={{ display: 'flex', gap: 1, mb: 2, flexWrap: 'wrap' }}>
        <PhaseChip phase={jira.phase} />
        <PriorityChip priority={jira.priority} />
        <Chip size="small" label={label(jira.type)} variant="outlined" />
        <Chip size="small" label={`Month ${jira.month}`} variant="outlined" />
        {jira.carryForwardCount > 0 && <Chip size="small" color="warning" label={`Carried forward x${jira.carryForwardCount}`} />}
        {jira.overdue && <Chip size="small" color="error" label="Overdue" />}
        {jira.openBlockers > 0 && <Chip size="small" color="error" variant="outlined" label={`${jira.openBlockers} blocker(s)`} />}
      </Box>

      <Paper sx={{ p: 2, mb: 2 }}>
        <Stepper activeStep={index} alternativeLabel>
          {PHASES.map((p) => (
            <Step key={p} completed={PHASES.indexOf(p) < index}>
              <StepLabel>{label(p)}</StepLabel>
            </Step>
          ))}
        </Stepper>
        {can.contribute(user.role) && (
          <Box sx={{ display: 'flex', gap: 2, justifyContent: 'center', mt: 2, flexWrap: 'wrap', alignItems: 'center' }}>
            {canAdvance && (
              <Button variant="contained" disabled={transition.isPending} onClick={() => transition.mutate(next)}>
                {owner === 'DEVELOPER' ? 'Submit for testing' : `Move to ${label(next)}`}
              </Button>
            )}
            {admin && (
              <>
                <TextField select label="Move to any phase" value={target} onChange={(e) => setTarget(e.target.value as Phase)} sx={{ width: 240 }}>
                  {PHASES.filter((p) => p !== jira.phase).map((p) => (
                    <MenuItem key={p} value={p}>
                      {label(p)}
                    </MenuItem>
                  ))}
                </TextField>
                <Button variant="outlined" disabled={!target || transition.isPending} onClick={() => target && transition.mutate(target)}>
                  Move
                </Button>
              </>
            )}
            {!canAdvance && !admin && (
              <Typography variant="body2" color="text.secondary">
                You can move this Jira once it reaches a phase you own.
              </Typography>
            )}
          </Box>
        )}
      </Paper>

      <Tabs value={tab} onChange={(_, v: string) => setTab(v)} variant="scrollable" scrollButtons="auto" sx={{ mb: 2 }}>
        <Tab value="overview" label="Overview" />
        <Tab value="design" label="Design (BA)" />
        <Tab value="development" label="Development" />
        <Tab value="testing" label="Testing" />
        <Tab value="openPoints" label={`Open points (${jira.openPoints})`} />
        <Tab value="blockers" label={`Blockers (${jira.openBlockers})`} />
        <Tab value="documents" label="Documents" />
        <Tab value="time" label="Time" />
        <Tab value="history" label="History" />
      </Tabs>

      <Paper sx={{ p: 2 }}>
        {tab === 'overview' && (
          <Grid container spacing={2}>
            <Field title="Project">{jira.project.name}</Field>
            <Field title="Client">{jira.clientName}</Field>
            <Field title="Sprint">{jira.sprint}</Field>
            <Field title="Release">{jira.releaseName}</Field>
            <Field title="Business analyst">{jira.assignedBa?.name}</Field>
            <Field title="Developer">{jira.assignedDeveloper?.name}</Field>
            <Field title="Tester">{jira.assignedTester?.name}</Field>
            <Field title="Due date">{formatDate(jira.dueDate)}</Field>
            <Field title="Complexity">{label(jira.complexity)}</Field>
            <Field title="Story points">{jira.storyPoints?.toString()}</Field>
            <Field title="Estimation (h)">{jira.estimationHours?.toString()}</Field>
            <Field title="Logged (h)">{jira.loggedHours.toString()}</Field>
            <Grid size={12}>
              <Typography variant="caption" color="text.secondary">
                Description
              </Typography>
              <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}>
                {jira.description || '-'}
              </Typography>
            </Grid>
            <Grid size={12}>
              <Typography variant="caption" color="text.secondary">
                Business information
              </Typography>
              <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}>
                {jira.businessInfo || '-'}
              </Typography>
            </Grid>
          </Grid>
        )}
        {tab === 'design' && <DesignSection key={`${jira.id}-${jira.phase}`} jira={jira} canEdit={canDesign} onSaved={setJira} />}
        {tab === 'development' && <DevelopmentSection key={`${jira.id}-${jira.phase}`} jira={jira} canEdit={canDevelop} onSaved={setJira} />}
        {tab === 'testing' && <TestingSection key={`${jira.id}-${jira.phase}`} jira={jira} canEdit={canTest} onSaved={setJira} />}
        {tab === 'openPoints' && <ItemsTab jiraId={jira.id} kind="openPoints" canEdit={can.manageOpenPoints(user.role)} />}
        {tab === 'blockers' && <ItemsTab jiraId={jira.id} kind="blockers" canEdit={can.contribute(user.role)} />}
        {tab === 'documents' && <DocumentsTab jiraId={jira.id} canEdit={can.contribute(user.role)} />}
        {tab === 'time' && <TimeTab jiraId={jira.id} canEdit={canDevelop} />}
        {tab === 'history' && <HistoryTab jiraId={jira.id} />}
      </Paper>

      <JiraFormDialog open={editing} onClose={() => setEditing(false)} jira={jira} />
    </>
  )
}
