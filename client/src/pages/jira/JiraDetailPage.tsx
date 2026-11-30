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
import ArrowBackRounded from '@mui/icons-material/ArrowBackRounded'
import EditOutlined from '@mui/icons-material/EditOutlined'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState, type ReactNode } from 'react'
import { Link as RouterLink, useParams, useSearchParams } from 'react-router-dom'
import { jiraApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { PHASES, type Jira, type Phase, type Role, type User } from '../../api/types'
import { can } from '../../auth/permissions'
import { useToast } from '../../components/Toast'
import {
  PageHeader,
  PhaseChip,
  PriorityChip,
  ProgressBar,
  Section,
  SoftChip,
  StatusChip,
  UserAvatar,
  formatDate,
  label,
} from '../../components/ui'
import { stla } from '../../design/colors'
import { useAppSelector } from '../../store/store'
import { formatLongDate } from '../../utils/dates'
import { DocumentsTab } from './DocumentsTab'
import { HistoryTab, TimeTab } from './ExtraTabs'
import { ItemsTab } from './ItemsTab'
import { JiraFormDialog } from './JiraFormDialog'
import { DesignSection, DevelopmentSection, TestingSection } from './SectionForms'
import { TimelineTab } from './TimelineTab'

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

function Detail({ title, children }: { title: string; children: ReactNode }) {
  return (
    <Grid size={{ xs: 6, md: 3 }}>
      <Typography variant="caption" color="text.secondary">
        {title}
      </Typography>
      <Typography variant="body2" component="div" sx={{ fontWeight: 500 }}>
        {children || '-'}
      </Typography>
    </Grid>
  )
}

function Person({ role, name }: { role: string; name?: string }) {
  return (
    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.25 }}>
      <UserAvatar name={name} size={30} tooltip={false} />
      <Box>
        <Typography variant="body2" sx={{ fontWeight: 600, lineHeight: 1.2 }}>
          {name ?? 'Unassigned'}
        </Typography>
        <Typography variant="caption" color="text.secondary">
          {role}
        </Typography>
      </Box>
    </Box>
  )
}

export function JiraDetailPage() {
  const id = Number(useParams().id)
  const toast = useToast()
  const queryClient = useQueryClient()
  const user = useAppSelector((s) => s.auth.user)
  const [params, setParams] = useSearchParams()
  const tab = params.get('tab') ?? 'overview'
  const setTab = (value: string) => setParams({ tab: value }, { replace: true })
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
      void queryClient.invalidateQueries({ queryKey: ['reports'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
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
  const update = jira.latestUpdate

  return (
    <>
      <PageHeader
        title={`${jira.jiraKey} - ${jira.title}`}
        subtitle={[jira.project.name, jira.clientName].filter(Boolean).join(' - ')}
        actions={
          <>
            <Button component={RouterLink} to="/jiras" startIcon={<ArrowBackRounded />}>
              Tracker
            </Button>
            {can.manage(user.role) && (
              <Button variant="outlined" startIcon={<EditOutlined />} onClick={() => setEditing(true)}>
                Edit / assign
              </Button>
            )}
          </>
        }
      />

      <Paper sx={{ p: 2.5, mb: 2, display: 'flex', gap: 2.5, alignItems: 'center', flexWrap: 'wrap' }}>
        <Box sx={{ display: 'flex', gap: 1, flexWrap: 'wrap', flex: 1, minWidth: 260 }}>
          <PhaseChip phase={jira.phase} />
          <PriorityChip priority={jira.priority} />
          <Chip size="small" variant="outlined" label={label(jira.type)} />
          <Chip size="small" variant="outlined" label={`Month ${jira.month}`} />
          {jira.carryForwardCount > 0 && <SoftChip text={`Carried forward x${jira.carryForwardCount}`} color={stla.orange} />}
          {jira.overdue && <SoftChip text="Overdue" color={stla.tangerine} dot />}
          {jira.openBlockers > 0 && <SoftChip text={`${jira.openBlockers} blocker${jira.openBlockers > 1 ? 's' : ''}`} color={stla.tangerine} dot />}
        </Box>
        <Box sx={{ width: { xs: '100%', sm: 320 } }}>
          <Typography variant="caption" color="text.secondary">
            Overall progress
          </Typography>
          <ProgressBar value={jira.progressPercent} minWidth={200} />
        </Box>
      </Paper>

      <Paper sx={{ p: 2.5, mb: 2 }}>
        <Stepper activeStep={index} alternativeLabel>
          {PHASES.map((p) => (
            <Step key={p} completed={PHASES.indexOf(p) < index}>
              <StepLabel>{label(p)}</StepLabel>
            </Step>
          ))}
        </Stepper>
        {can.contribute(user.role) && (
          <Box sx={{ display: 'flex', gap: 2, justifyContent: 'center', mt: 2.5, flexWrap: 'wrap', alignItems: 'center' }}>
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

      <Tabs value={tab} onChange={(_, v: string) => setTab(v)} variant="scrollable" scrollButtons="auto" sx={{ mb: 2, borderBottom: 1, borderColor: 'divider' }}>
        <Tab value="overview" label="Overview" />
        <Tab value="timeline" label="Timeline" />
        <Tab value="design" label="Design (BA)" />
        <Tab value="development" label="Development" />
        <Tab value="testing" label="Testing" />
        <Tab value="openPoints" label={`Open points (${jira.openPoints})`} />
        <Tab value="blockers" label={`Blockers (${jira.openBlockers})`} />
        <Tab value="documents" label="Documents" />
        <Tab value="time" label="Time" />
        <Tab value="history" label="Audit" />
      </Tabs>

      {tab === 'overview' && (
        <Grid container spacing={2}>
          <Grid size={{ xs: 12, lg: 8 }}>
            <Section title="Details" sx={{ height: '100%' }}>
              <Grid container spacing={2}>
                <Detail title="Project">{jira.project.name}</Detail>
                <Detail title="Client">{jira.clientName}</Detail>
                <Detail title="Sprint">{jira.sprint}</Detail>
                <Detail title="Release">{jira.releaseName}</Detail>
                <Detail title="Due date">{formatDate(jira.dueDate)}</Detail>
                <Detail title="Complexity">{label(jira.complexity)}</Detail>
                <Detail title="Story points">{jira.storyPoints?.toString()}</Detail>
                <Detail title="Estimation (h)">{jira.estimationHours?.toString()}</Detail>
                <Detail title="Logged (h)">{jira.loggedHours.toString()}</Detail>
                <Detail title="Created">{formatDate(jira.createdAt)}</Detail>
                <Detail title="Completed">{formatDate(jira.completedAt)}</Detail>
                <Detail title="Code review rejections">{jira.codeReviewRejections.toString()}</Detail>
                <Grid size={12}>
                  <Box sx={{ display: 'flex', gap: 4, flexWrap: 'wrap', py: 1 }}>
                    <Person role="Business analyst" name={jira.assignedBa?.name} />
                    <Person role="Developer" name={jira.assignedDeveloper?.name} />
                    <Person role="Tester" name={jira.assignedTester?.name} />
                  </Box>
                </Grid>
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
            </Section>
          </Grid>
          <Grid size={{ xs: 12, lg: 4 }}>
            <Box sx={{ display: 'grid', gap: 2 }}>
              <Section
                title="Latest update"
                actions={
                  <Button size="small" onClick={() => setTab('timeline')}>
                    Timeline
                  </Button>
                }
              >
                {update ? (
                  <Box sx={{ display: 'grid', gap: 1 }}>
                    <Typography variant="caption" color="text.secondary">
                      {formatLongDate(update.date)} - {update.author}
                    </Typography>
                    {update.completed && <Typography variant="body2">{update.completed}</Typography>}
                    {update.statusNote && (
                      <Typography variant="body2" color="text.secondary">
                        Status: {update.statusNote}
                      </Typography>
                    )}
                    {update.nextSteps && (
                      <Typography variant="body2">
                        <strong>Next:</strong> {update.nextSteps}
                      </Typography>
                    )}
                    {update.blockers && (
                      <Typography variant="body2" color="error">
                        <strong>Blocker:</strong> {update.blockers}
                      </Typography>
                    )}
                    {update.comments && (
                      <Typography variant="body2" sx={{ whiteSpace: 'pre-wrap' }}>
                        {(update.completed || update.statusNote || update.nextSteps || update.blockers) && <strong>Comments: </strong>}
                        {update.comments}
                      </Typography>
                    )}
                  </Box>
                ) : (
                  <Typography variant="body2" color="text.secondary">
                    No updates yet. Post the first one from the Timeline tab.
                  </Typography>
                )}
              </Section>
              <Section title="Status at a glance">
                <Box sx={{ display: 'grid', gap: 1.25 }}>
                  {(
                    [
                      ['Design', jira.designStatus],
                      ['Development', jira.devStatus],
                      ['Code review', jira.codeReviewStatus],
                      ['Testing', jira.testCaseStatus],
                      ['Business validation', jira.businessValidationStatus],
                    ] as const
                  ).map(([title, status]) => (
                    <Box key={title} sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <Typography variant="body2" color="text.secondary">
                        {title}
                      </Typography>
                      <StatusChip status={status} />
                    </Box>
                  ))}
                </Box>
              </Section>
            </Box>
          </Grid>
        </Grid>
      )}
      {tab === 'timeline' && <TimelineTab jira={jira} user={user} />}
      <Box sx={{ display: ['design', 'development', 'testing', 'openPoints', 'blockers', 'documents', 'time', 'history'].includes(tab) ? 'block' : 'none' }}>
        <Paper sx={{ p: 2.5 }}>
          {tab === 'design' && <DesignSection key={`${jira.id}-${jira.phase}`} jira={jira} canEdit={canDesign} onSaved={setJira} />}
          {tab === 'development' && <DevelopmentSection key={`${jira.id}-${jira.phase}`} jira={jira} canEdit={canDevelop} onSaved={setJira} />}
          {tab === 'testing' && <TestingSection key={`${jira.id}-${jira.phase}`} jira={jira} canEdit={canTest} onSaved={setJira} />}
          {tab === 'openPoints' && <ItemsTab jiraId={jira.id} kind="openPoints" canEdit={can.manageOpenPoints(user.role)} />}
          {tab === 'blockers' && <ItemsTab jiraId={jira.id} kind="blockers" canEdit={can.contribute(user.role)} />}
          {tab === 'documents' && <DocumentsTab jiraId={jira.id} canEdit={can.contribute(user.role)} />}
          {tab === 'time' && <TimeTab jiraId={jira.id} canEdit={canDevelop} />}
          {tab === 'history' && <HistoryTab jiraId={jira.id} />}
        </Paper>
      </Box>

      <JiraFormDialog open={editing} onClose={() => setEditing(false)} jira={jira} />
    </>
  )
}
