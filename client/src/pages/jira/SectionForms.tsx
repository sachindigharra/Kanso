import { Alert, Box, Button, Grid, TextField } from '@mui/material'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { jiraApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import {
  CODE_REVIEW_STATUSES,
  TEST_STATUSES,
  WORK_STATUSES,
  type CodeReviewStatus,
  type Jira,
  type TestStatus,
  type WorkStatus,
} from '../../api/types'
import { DateField, EnumSelect, clean, toNumber } from '../../components/ui'
import { useToast } from '../../components/Toast'

interface SectionProps {
  jira: Jira
  canEdit: boolean
  onSaved: (jira: Jira) => void
}

function useSectionSave(save: () => Promise<Jira>, onSaved: (jira: Jira) => void) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [error, setError] = useState<string | null>(null)
  const mutation = useMutation({
    mutationFn: save,
    onSuccess: (jira) => {
      setError(null)
      toast('Saved')
      onSaved(jira)
      void queryClient.invalidateQueries({ queryKey: ['jiras'] })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
    onError: (e) => setError(errorMessage(e)),
  })
  return { error, mutation }
}

function SaveBar({ canEdit, pending, error, onSave }: { canEdit: boolean; pending: boolean; error: string | null; onSave: () => void }) {
  return (
    <>
      {error && (
        <Grid size={12}>
          <Alert severity="error">{error}</Alert>
        </Grid>
      )}
      <Grid size={12}>
        {canEdit ? (
          <Button variant="contained" onClick={onSave} disabled={pending}>
            Save changes
          </Button>
        ) : (
          <Alert severity="info">Only the assigned person or an admin can edit this section.</Alert>
        )}
      </Grid>
    </>
  )
}

export function DesignSection({ jira, canEdit, onSaved }: SectionProps) {
  const [form, setForm] = useState({
    designStatus: jira.designStatus,
    fsdLink: jira.fsdLink ?? '',
    designChangesCount: jira.designChangesCount.toString(),
    designPlannedDate: jira.designPlannedDate ?? '',
    designActualDate: jira.designActualDate ?? '',
  })
  const { error, mutation } = useSectionSave(
    () =>
      jiraApi.updateDesign(
        jira.id,
        clean({ ...form, designChangesCount: toNumber(form.designChangesCount) }),
      ),
    onSaved,
  )
  return (
    <Grid container spacing={2}>
      <Grid size={{ xs: 12, sm: 4 }}>
        <EnumSelect<WorkStatus> label="Design status" value={form.designStatus} options={WORK_STATUSES} disabled={!canEdit} onChange={(v) => setForm({ ...form, designStatus: v })} />
      </Grid>
      <Grid size={{ xs: 12, sm: 8 }}>
        <TextField label="FSD link" value={form.fsdLink} disabled={!canEdit} onChange={(e) => setForm({ ...form, fsdLink: e.target.value })} />
      </Grid>
      <Grid size={{ xs: 12, sm: 4 }}>
        <TextField label="Design changes" type="number" value={form.designChangesCount} disabled={!canEdit} onChange={(e) => setForm({ ...form, designChangesCount: e.target.value })} />
      </Grid>
      <Grid size={{ xs: 6, sm: 4 }}>
        <DateField label="Planned date" value={form.designPlannedDate} disabled={!canEdit} onChange={(v) => setForm({ ...form, designPlannedDate: v })} />
      </Grid>
      <Grid size={{ xs: 6, sm: 4 }}>
        <DateField label="Actual date" value={form.designActualDate} disabled={!canEdit} onChange={(v) => setForm({ ...form, designActualDate: v })} />
      </Grid>
      <SaveBar canEdit={canEdit} pending={mutation.isPending} error={error} onSave={() => mutation.mutate()} />
    </Grid>
  )
}

export function DevelopmentSection({ jira, canEdit, onSaved }: SectionProps) {
  const [form, setForm] = useState({
    devStatus: jira.devStatus,
    codeReviewStatus: jira.codeReviewStatus,
    devPlannedDate: jira.devPlannedDate ?? '',
    devActualDate: jira.devActualDate ?? '',
    technicalNotes: jira.technicalNotes ?? '',
  })
  const { error, mutation } = useSectionSave(() => jiraApi.updateDevelopment(jira.id, clean(form)), onSaved)
  return (
    <Grid container spacing={2}>
      <Grid size={{ xs: 12, sm: 4 }}>
        <EnumSelect<WorkStatus> label="Development status" value={form.devStatus} options={WORK_STATUSES} disabled={!canEdit} onChange={(v) => setForm({ ...form, devStatus: v })} />
      </Grid>
      <Grid size={{ xs: 12, sm: 4 }}>
        <EnumSelect<CodeReviewStatus> label="Code review" value={form.codeReviewStatus} options={CODE_REVIEW_STATUSES} disabled={!canEdit} onChange={(v) => setForm({ ...form, codeReviewStatus: v })} />
      </Grid>
      <Grid size={{ xs: 12, sm: 4 }}>
        <Box sx={{ color: 'text.secondary', fontSize: 14, pt: 1 }}>
          Review rejections: {jira.codeReviewRejections} · Reopened: {jira.reopenCount} · Logged: {jira.loggedHours}h
        </Box>
      </Grid>
      <Grid size={{ xs: 6, sm: 4 }}>
        <DateField label="Planned date" value={form.devPlannedDate} disabled={!canEdit} onChange={(v) => setForm({ ...form, devPlannedDate: v })} />
      </Grid>
      <Grid size={{ xs: 6, sm: 4 }}>
        <DateField label="Actual date" value={form.devActualDate} disabled={!canEdit} onChange={(v) => setForm({ ...form, devActualDate: v })} />
      </Grid>
      <Grid size={12}>
        <TextField label="Technical notes" multiline minRows={3} value={form.technicalNotes} disabled={!canEdit} onChange={(e) => setForm({ ...form, technicalNotes: e.target.value })} />
      </Grid>
      <SaveBar canEdit={canEdit} pending={mutation.isPending} error={error} onSave={() => mutation.mutate()} />
    </Grid>
  )
}

export function TestingSection({ jira, canEdit, onSaved }: SectionProps) {
  const [form, setForm] = useState({
    testCaseStatus: jira.testCaseStatus,
    testCompletionPercent: jira.testCompletionPercent.toString(),
    defectCount: jira.defectCount.toString(),
    uatDefects: jira.uatDefects.toString(),
    prodDefects: jira.prodDefects.toString(),
    testPlannedDate: jira.testPlannedDate ?? '',
    testActualDate: jira.testActualDate ?? '',
    testExecutionHours: jira.testExecutionHours.toString(),
  })
  const { error, mutation } = useSectionSave(
    () =>
      jiraApi.updateTesting(
        jira.id,
        clean({
          ...form,
          testCompletionPercent: toNumber(form.testCompletionPercent),
          defectCount: toNumber(form.defectCount),
          uatDefects: toNumber(form.uatDefects),
          prodDefects: toNumber(form.prodDefects),
          testExecutionHours: toNumber(form.testExecutionHours),
        }),
      ),
    onSaved,
  )
  const number = (key: 'testCompletionPercent' | 'defectCount' | 'uatDefects' | 'prodDefects' | 'testExecutionHours', title: string) => (
    <Grid size={{ xs: 6, sm: 4 }}>
      <TextField label={title} type="number" value={form[key]} disabled={!canEdit} onChange={(e) => setForm({ ...form, [key]: e.target.value })} />
    </Grid>
  )
  return (
    <Grid container spacing={2}>
      <Grid size={{ xs: 12, sm: 4 }}>
        <EnumSelect<TestStatus> label="Test case status" value={form.testCaseStatus} options={TEST_STATUSES} disabled={!canEdit} onChange={(v) => setForm({ ...form, testCaseStatus: v })} />
      </Grid>
      {number('testCompletionPercent', 'Testing completion %')}
      {number('testExecutionHours', 'Execution hours')}
      {number('defectCount', 'Defects')}
      {number('uatDefects', 'UAT defects')}
      {number('prodDefects', 'Production defects')}
      <Grid size={{ xs: 6, sm: 4 }}>
        <DateField label="Planned date" value={form.testPlannedDate} disabled={!canEdit} onChange={(v) => setForm({ ...form, testPlannedDate: v })} />
      </Grid>
      <Grid size={{ xs: 6, sm: 4 }}>
        <DateField label="Actual date" value={form.testActualDate} disabled={!canEdit} onChange={(v) => setForm({ ...form, testActualDate: v })} />
      </Grid>
      <SaveBar canEdit={canEdit} pending={mutation.isPending} error={error} onSave={() => mutation.mutate()} />
    </Grid>
  )
}
