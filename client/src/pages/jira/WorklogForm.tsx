import { Alert, Box, Button, Checkbox, FormControlLabel, Grid, Slider, TextField, Typography } from '@mui/material'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { worklogApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import {
  TEST_STATUSES,
  VALIDATION_STATUSES,
  type Jira,
  type Role,
  type TestStatus,
  type ValidationStatus,
  type WorklogInput,
} from '../../api/types'
import { useToast } from '../../components/Toast'
import { DateField, EnumSelect, Section } from '../../components/ui'
import { todayIso } from '../../utils/dates'

const EMPTY = {
  entryDate: todayIso(),
  completedToday: '',
  statusNote: '',
  nextSteps: '',
  blockers: '',
  raiseBlocker: false,
  testingActivities: '',
  testingStatus: '' as TestStatus | '',
  validationStatus: '' as ValidationStatus | '',
  comments: '',
}

/** The daily update form: what was done, progress, next steps, blockers, testing, business validation, comments. */
export function WorklogForm({ jira, role }: { jira: Jira; role: Role }) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const [form, setForm] = useState(EMPTY)
  const [progress, setProgress] = useState(jira.progressPercent)
  const [progressTouched, setProgressTouched] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const canTest = role === 'TESTER' || role === 'ADMIN'
  const canValidate = role === 'BUSINESS_ANALYST' || role === 'TESTER' || role === 'ADMIN'
  const set = <K extends keyof typeof EMPTY>(key: K, value: (typeof EMPTY)[K]) => setForm((f) => ({ ...f, [key]: value }))

  const text = (value: string) => value.trim() || undefined
  const body: WorklogInput = {
    entryDate: form.entryDate && form.entryDate !== todayIso() ? form.entryDate : undefined,
    completedToday: text(form.completedToday),
    progressPercent: progressTouched ? progress : undefined,
    statusNote: text(form.statusNote),
    nextSteps: text(form.nextSteps),
    blockers: text(form.blockers),
    raiseBlocker: form.raiseBlocker && text(form.blockers) ? true : undefined,
    testingActivities: canTest ? text(form.testingActivities) : undefined,
    testingStatus: canTest && form.testingStatus ? form.testingStatus : undefined,
    validationStatus: canValidate && form.validationStatus ? form.validationStatus : undefined,
    comments: text(form.comments),
  }
  const hasContent = [
    body.completedToday,
    body.progressPercent,
    body.statusNote,
    body.nextSteps,
    body.blockers,
    body.testingActivities,
    body.testingStatus,
    body.validationStatus,
    body.comments,
  ].some((v) => v !== undefined)

  const post = useMutation({
    mutationFn: () => worklogApi.add(jira.id, body),
    onSuccess: () => {
      toast('Update posted')
      setForm({ ...EMPTY, entryDate: todayIso() })
      setProgressTouched(false)
      setError(null)
      void queryClient.invalidateQueries({ queryKey: ['jira', jira.id] })
      void queryClient.invalidateQueries({ queryKey: ['jiras'] })
      void queryClient.invalidateQueries({ queryKey: ['reports'] })
      void queryClient.invalidateQueries({ queryKey: ['dashboard'] })
      void queryClient.invalidateQueries({ queryKey: ['worklogs'] })
    },
    onError: (e) => setError(errorMessage(e)),
  })

  const shown = progressTouched ? progress : jira.progressPercent

  return (
    <Section title="Post an update" subtitle="Add what happened today. Only the fields you fill in are saved." sx={{ mb: 3 }}>
      <Grid container spacing={2}>
        {error && (
          <Grid size={12}>
            <Alert severity="error">{error}</Alert>
          </Grid>
        )}
        <Grid size={{ xs: 12, sm: 4, md: 3 }}>
          <DateField label="Update date" value={form.entryDate} onChange={(v) => set('entryDate', v)} />
        </Grid>
        <Grid size={{ xs: 12, sm: 8, md: 9 }}>
          <TextField
            label="What was completed today?"
            multiline
            minRows={2}
            value={form.completedToday}
            onChange={(e) => set('completedToday', e.target.value)}
            slotProps={{ htmlInput: { maxLength: 2000 } }}
          />
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <Typography variant="body2" color="text.secondary" id="progress-slider">
            Current progress: <strong>{shown}%</strong>
            {!progressTouched && ' (move the slider to update it)'}
          </Typography>
          <Slider
            aria-labelledby="progress-slider"
            value={shown}
            min={0}
            max={100}
            step={5}
            marks
            valueLabelDisplay="auto"
            onChange={(_, value) => {
              setProgress(value)
              setProgressTouched(true)
            }}
          />
          <TextField
            label="Current status"
            placeholder="e.g. Waiting for code review"
            value={form.statusNote}
            onChange={(e) => set('statusNote', e.target.value)}
            slotProps={{ htmlInput: { maxLength: 500 } }}
          />
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <TextField
            label="Planned next steps"
            multiline
            minRows={4}
            value={form.nextSteps}
            onChange={(e) => set('nextSteps', e.target.value)}
            slotProps={{ htmlInput: { maxLength: 2000 } }}
          />
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <TextField
            label="Blockers or dependencies"
            multiline
            minRows={2}
            value={form.blockers}
            onChange={(e) => set('blockers', e.target.value)}
            slotProps={{ htmlInput: { maxLength: 2000 } }}
          />
          {form.blockers.trim() && (
            <FormControlLabel
              control={<Checkbox checked={form.raiseBlocker} onChange={(e) => set('raiseBlocker', e.target.checked)} />}
              label="Also raise as a tracked blocker (stops submission for testing until resolved)"
            />
          )}
        </Grid>
        <Grid size={{ xs: 12, md: 6 }}>
          <TextField
            label="Comments"
            multiline
            minRows={2}
            value={form.comments}
            onChange={(e) => set('comments', e.target.value)}
            slotProps={{ htmlInput: { maxLength: 4000 } }}
          />
        </Grid>
        {canTest && (
          <>
            <Grid size={{ xs: 12, md: 8 }}>
              <TextField
                label="Tester activities"
                multiline
                minRows={2}
                value={form.testingActivities}
                onChange={(e) => set('testingActivities', e.target.value)}
                slotProps={{ htmlInput: { maxLength: 2000 } }}
              />
            </Grid>
            <Grid size={{ xs: 12, md: 4 }}>
              <EnumSelect<TestStatus>
                label="Testing status"
                value={form.testingStatus}
                options={TEST_STATUSES}
                allowEmpty="No change"
                onChange={(v) => set('testingStatus', v)}
              />
            </Grid>
          </>
        )}
        {canValidate && (
          <Grid size={{ xs: 12, md: 4 }}>
            <EnumSelect<ValidationStatus>
              label="Business validation"
              value={form.validationStatus}
              options={VALIDATION_STATUSES}
              allowEmpty="No change"
              onChange={(v) => set('validationStatus', v)}
            />
          </Grid>
        )}
        <Grid size={12}>
          <Box sx={{ display: 'flex', gap: 1.5 }}>
            <Button variant="contained" disabled={!hasContent || post.isPending} onClick={() => post.mutate()}>
              {post.isPending ? 'Posting...' : 'Post update'}
            </Button>
            <Button
              disabled={post.isPending}
              onClick={() => {
                setForm({ ...EMPTY, entryDate: todayIso() })
                setProgressTouched(false)
                setError(null)
              }}
            >
              Clear
            </Button>
          </Box>
        </Grid>
      </Grid>
    </Section>
  )
}
