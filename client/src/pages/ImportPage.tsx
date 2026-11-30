import {
  Accordion,
  AccordionDetails,
  AccordionSummary,
  Alert,
  Box,
  Button,
  FormControlLabel,
  Grid,
  MenuItem,
  Paper,
  Switch,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Typography,
  alpha,
} from '@mui/material'
import CloudUploadOutlined from '@mui/icons-material/CloudUploadOutlined'
import ExpandMoreRounded from '@mui/icons-material/ExpandMoreRounded'
import FileDownloadOutlined from '@mui/icons-material/FileDownloadOutlined'
import InsertDriveFileOutlined from '@mui/icons-material/InsertDriveFileOutlined'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useRef, useState, type KeyboardEvent } from 'react'
import { downloadFile, importApi, projectApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import type { ImportReport, ImportRow } from '../api/types'
import { useToast } from '../components/Toast'
import { PageHeader, Section, SoftChip, StatCard } from '../components/ui'
import { stla } from '../design/colors'
import { currentMonth } from '../utils/dates'

const MAX_BYTES = 10 * 1024 * 1024

function formatSize(bytes: number) {
  if (bytes < 1024) return `${bytes} bytes`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

const ACTION_STYLE: Record<ImportRow['action'], { text: string; plannedText: string; color: string }> = {
  CREATE: { text: 'Created', plannedText: 'Will create', color: stla.mint },
  UPDATE: { text: 'Updated', plannedText: 'Will update', color: stla.blue2 },
  UNCHANGED: { text: 'Unchanged', plannedText: 'Unchanged', color: stla.grey500 },
  ERROR: { text: 'Skipped', plannedText: 'Will skip', color: stla.tangerine },
}

const COLUMNS: [string, string][] = [
  ['Jira ID (required)', 'Jira ID, Key, Issue Key, Ticket. Notes after the key are fine ("ABC-12 (Legal UK)"), and so is a Jira link.'],
  ['Title (required for new Jira)', 'Title, Summary. In a release tracker the Description column is the title.'],
  ['Status', 'Design, Development, Testing, UAT, Ready for deployment, Deployed, Closed. Common Jira statuses (To Do, In Progress, In QA, Done...) are mapped.'],
  ['Project', 'Must already exist, or choose a default project above (a single project is chosen for you).'],
  ['Month', 'yyyy-MM (for example 2026-11). Otherwise the month named in the sheet or file name ("March Release 2026"), then the release, then the default below.'],
  ['Type, Priority, Complexity', 'Feature, Bug, Task...; Critical/Blocker/Urgent/P1, High/Major/P2, Medium, Low/Minor; Low, Medium, High. CRITICAL is read as the priority.'],
  ['Sprint, Release, Version, Client, Business Info, Description, FSD Link', 'Free text. Release and Version are combined into the release name.'],
  ['Estimation (h), Story Points, Progress %', 'Numbers. Progress is 0 to 100.'],
  ['Due Date, Created Date, Completed Date, Go Live, Delivery', 'yyyy-MM-dd, dd/MM/yyyy, 31-Dec-2026 or 16-Sep (the year comes from the tracking month). Excel date cells work too. Go Live or Delivery is the due date.'],
  ['Business Analyst, Developer, Tester, Assignee', 'Name, e-mail or a first name that belongs to one user with that role. An Assignee cell may read "BA: Ana / Dev: Bo / Test: Cy" or "Bo/Cy". People without an account are kept in the notes.'],
  ['Business Validation, Testing Status', 'Not started, In progress, Validated / Passed, Rejected / Failed'],
  ['Stage columns (release trackers)', 'SFD or Design %, Dev completion %, SIT %, UAT %, NRT %, Go Live. Without a Status column the phase and progress are worked out from them; "100%", "Done", "NA" and "Not started" are understood. With nothing readable, the latest dated comment is used.'],
  ['Comment', 'Lines starting with a date ("18/05: NRT completed") become dated timeline entries, marked as imported. Importing the same sheet again adds nothing twice.'],
  ['Sheets and tables', 'Every visible sheet of a workbook is read. Repeated header rows and titles such as "Defect List" are skipped, and a table with its own header (Defect ID, Parent Jira...) is read with that header.'],
]

export function ImportPage() {
  const toast = useToast()
  const queryClient = useQueryClient()
  const input = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)
  const [projectChoice, setProjectChoice] = useState<string | null>(null)
  const [month, setMonth] = useState(currentMonth())
  const [report, setReport] = useState<ImportReport | null>(null)
  const [onlyProblems, setOnlyProblems] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [dragging, setDragging] = useState(false)

  const projects = useQuery({ queryKey: ['projects'], queryFn: projectApi.list })
  // With a single project there is nothing to choose, so it is used unless "None" is picked on purpose.
  const onlyProject = projects.data?.length === 1 ? projects.data[0].id.toString() : ''
  const projectId = projectChoice ?? onlyProject

  const run = useMutation({
    mutationFn: (dryRun: boolean) =>
      importApi.run(file as File, { projectId: projectId ? Number(projectId) : undefined, month: month || undefined, dryRun }),
    onSuccess: (result) => {
      setReport(result)
      setError(null)
      if (!result.dryRun) {
        toast(`Import finished: ${result.created} created, ${result.updated} updated, ${result.failed} skipped`)
        void queryClient.invalidateQueries()
      }
    },
    onError: (e) => setError(errorMessage(e)),
  })

  function pick(candidate: File | undefined) {
    if (!candidate) return
    const name = candidate.name.toLowerCase()
    setReport(null)
    if (!name.endsWith('.xlsx') && !name.endsWith('.csv')) {
      setFile(null)
      setError('Choose an Excel (.xlsx) or CSV (.csv) file. Legacy .xls files must be saved as .xlsx first.')
      return
    }
    if (candidate.size > MAX_BYTES) {
      setFile(null)
      setError('The file is larger than 10 MB.')
      return
    }
    setError(null)
    setFile(candidate)
  }

  async function template() {
    try {
      await downloadFile(importApi.templatePath, 'kanso-jira-import-template.csv')
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  const canImport = !!file && !!report && report.dryRun && report.fileErrors.length === 0 && report.created + report.updated > 0
  const rows = (report?.rows ?? []).filter((r) => !onlyProblems || r.errors.length > 0 || r.warnings.length > 0)

  return (
    <>
      <PageHeader
        title="Import from Excel or CSV"
        subtitle="Replace the Excel tracker: upload it once, check the result, then import. Flat Jira exports and release trackers with stage columns are both understood. Existing Jira are matched by Jira ID and updated."
        actions={
          <Button variant="outlined" startIcon={<FileDownloadOutlined />} onClick={template}>
            Download template
          </Button>
        }
      />

      <Grid container spacing={2} sx={{ mb: 2 }}>
        <Grid size={{ xs: 12, lg: 7 }}>
          <Section title="1. Choose the file" sx={{ height: '100%' }}>
            <Box
              role="button"
              tabIndex={0}
              aria-label="Choose a file to import"
              onClick={() => input.current?.click()}
              onKeyDown={(e: KeyboardEvent) => (e.key === 'Enter' || e.key === ' ') && input.current?.click()}
              onDragOver={(e) => {
                e.preventDefault()
                setDragging(true)
              }}
              onDragLeave={() => setDragging(false)}
              onDrop={(e) => {
                e.preventDefault()
                setDragging(false)
                pick(e.dataTransfer.files[0])
              }}
              sx={{
                border: 2,
                borderStyle: 'dashed',
                borderColor: dragging ? 'primary.main' : 'divider',
                bgcolor: (theme) => (dragging ? alpha(theme.palette.primary.main, 0.08) : 'transparent'),
                borderRadius: 3,
                p: 4,
                textAlign: 'center',
                cursor: 'pointer',
                transition: 'all 0.15s',
                '&:hover': { borderColor: 'primary.main' },
              }}
            >
              <input
                ref={input}
                hidden
                type="file"
                accept=".xlsx,.csv"
                onChange={(e) => {
                  pick(e.target.files?.[0])
                  e.target.value = ''
                }}
              />
              {file ? (
                <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, justifyContent: 'center' }}>
                  <InsertDriveFileOutlined color="primary" />
                  <Box sx={{ textAlign: 'left' }}>
                    <Typography variant="subtitle2">{file.name}</Typography>
                    <Typography variant="caption" color="text.secondary">
                      {formatSize(file.size)} - click to choose another file
                    </Typography>
                  </Box>
                </Box>
              ) : (
                <>
                  <CloudUploadOutlined sx={{ fontSize: 44, color: 'text.secondary' }} />
                  <Typography variant="subtitle1">Drop your .xlsx or .csv file here</Typography>
                  <Typography variant="body2" color="text.secondary">
                    or click to browse (up to 10 MB and 5,000 rows)
                  </Typography>
                </>
              )}
            </Box>
          </Section>
        </Grid>
        <Grid size={{ xs: 12, lg: 5 }}>
          <Section
            title="2. Defaults for missing values"
            subtitle="Used for rows without a Project or Month value. A month named in the sheet or file name is used first."
            sx={{ height: '100%' }}
          >
            <Box sx={{ display: 'grid', gap: 2 }}>
              <TextField select label="Default project" value={projectId} onChange={(e) => setProjectChoice(e.target.value)}>
                <MenuItem value="">None (every row needs a project)</MenuItem>
                {(projects.data ?? []).map((p) => (
                  <MenuItem key={p.id} value={p.id.toString()}>
                    {p.name}
                  </MenuItem>
                ))}
              </TextField>
              <TextField
                label="Default tracking month"
                type="month"
                value={month}
                onChange={(e) => setMonth(e.target.value)}
                slotProps={{ inputLabel: { shrink: true } }}
              />
            </Box>
          </Section>
        </Grid>
      </Grid>

      {error && (
        <Alert severity="error" sx={{ mb: 2 }}>
          {error}
        </Alert>
      )}

      <Paper sx={{ p: 2, mb: 2, display: 'flex', gap: 1.5, alignItems: 'center', flexWrap: 'wrap' }}>
        <Typography variant="subtitle2" sx={{ mr: 1 }}>
          3. Check, then import
        </Typography>
        <Button variant="outlined" disabled={!file || run.isPending} onClick={() => run.mutate(true)}>
          {run.isPending && run.variables === true ? 'Checking...' : 'Validate only'}
        </Button>
        <Button
          variant="contained"
          disabled={!canImport || run.isPending}
          onClick={() => {
            if (window.confirm(`Import ${report?.created ?? 0} new and update ${report?.updated ?? 0} existing Jira?`)) run.mutate(false)
          }}
        >
          {run.isPending && run.variables === false ? 'Importing...' : report?.dryRun ? `Import ${(report.created ?? 0) + (report.updated ?? 0)} rows` : 'Import'}
        </Button>
        {!report && <Typography variant="body2" color="text.secondary">Validation shows what would happen. Nothing is saved until you import.</Typography>}
      </Paper>

      {report && (
        <>
          {report.fileErrors.map((message) => (
            <Alert key={message} severity="error" sx={{ mb: 2 }}>
              {message}
            </Alert>
          ))}
          {report.ignoredColumns.length > 0 && (
            <Alert severity="info" sx={{ mb: 2 }}>
              These columns are not imported (no matching Kanso field): {report.ignoredColumns.join(', ')}
            </Alert>
          )}
          {report.ignoredRows > 0 && (
            <Alert severity="info" sx={{ mb: 2 }}>
              {report.ignoredRows} repeated header or section rows between the tables were skipped.
            </Alert>
          )}
          {report.notes.map((message) => (
            <Alert key={message} severity="info" sx={{ mb: 2 }}>
              {message}
            </Alert>
          ))}
          {!report.dryRun && (
            <Alert severity="success" sx={{ mb: 2 }}>
              Import finished. {report.created} created, {report.updated} updated, {report.unchanged} unchanged, {report.failed} skipped.
            </Alert>
          )}

          <Grid container spacing={2} sx={{ mb: 2 }}>
            {[
              { title: 'Rows read', value: report.totalRows, color: stla.blue },
              { title: report.dryRun ? 'Will create' : 'Created', value: report.created, color: stla.mint },
              { title: report.dryRun ? 'Will update' : 'Updated', value: report.updated, color: stla.blue2 },
              { title: 'Unchanged', value: report.unchanged, color: stla.grey500 },
              { title: 'Errors (skipped)', value: report.failed, color: stla.tangerine },
              { title: 'Warnings', value: report.warnings, color: stla.orange },
            ].map((card) => (
              <Grid key={card.title} size={{ xs: 6, md: 4, xl: 'grow' }}>
                <StatCard title={card.title} value={card.value} color={card.color} />
              </Grid>
            ))}
          </Grid>

          <Section
            title="Row by row"
            padded={false}
            actions={<FormControlLabel control={<Switch checked={onlyProblems} onChange={(e) => setOnlyProblems(e.target.checked)} />} label="Only rows with problems" />}
            sx={{ mb: 2 }}
          >
            <TableContainer sx={{ maxHeight: 520 }}>
              <Table size="small" stickyHeader>
                <TableHead>
                  <TableRow>
                    <TableCell>Row</TableCell>
                    <TableCell>Jira</TableCell>
                    <TableCell>Result</TableCell>
                    <TableCell>Changes</TableCell>
                    <TableCell sx={{ minWidth: 340 }}>Messages</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {rows.map((r) => {
                    const style = ACTION_STYLE[r.action]
                    return (
                      <TableRow key={`${r.sheet ?? ''}-${r.row}-${r.jiraKey ?? ''}`} hover>
                        <TableCell sx={{ whiteSpace: 'nowrap' }}>{r.sheet ? `${r.sheet} / ${r.row}` : r.row}</TableCell>
                        <TableCell sx={{ fontWeight: 700 }}>{r.jiraKey ?? '-'}</TableCell>
                        <TableCell>
                          <SoftChip text={report.dryRun ? style.plannedText : style.text} color={style.color} />
                        </TableCell>
                        <TableCell>{r.action === 'UPDATE' ? r.changes : '-'}</TableCell>
                        <TableCell>
                          {r.errors.map((m) => (
                            <Typography key={m} variant="body2" color="error">
                              {m}
                            </Typography>
                          ))}
                          {r.warnings.map((m) => (
                            <Typography key={m} variant="body2" sx={{ color: 'warning.main' }}>
                              {m}
                            </Typography>
                          ))}
                          {r.notes.map((m) => (
                            <Typography key={m} variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                              {m}
                            </Typography>
                          ))}
                          {r.errors.length === 0 && r.warnings.length === 0 && r.notes.length === 0 && (
                            <Typography variant="body2" color="text.secondary">
                              OK
                            </Typography>
                          )}
                        </TableCell>
                      </TableRow>
                    )
                  })}
                  {rows.length === 0 && (
                    <TableRow>
                      <TableCell colSpan={5}>
                        <Typography color="text.secondary">No rows to show.</Typography>
                      </TableCell>
                    </TableRow>
                  )}
                </TableBody>
              </Table>
            </TableContainer>
          </Section>
        </>
      )}

      <Accordion variant="outlined" disableGutters sx={{ borderRadius: 3, '&:before': { display: 'none' } }}>
        <AccordionSummary expandIcon={<ExpandMoreRounded />}>
          <Typography variant="subtitle2">Which columns can the file contain?</Typography>
        </AccordionSummary>
        <AccordionDetails>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 1.5 }}>
            Column names are matched ignoring case, spaces and punctuation. Put the header on any of the first rows. Rows are matched by Jira ID: new IDs
            are created, existing ones are updated from the non-empty cells (empty cells never clear data). CSV files may use comma, semicolon or tab
            separators.
          </Typography>
          <Table size="small">
            <TableBody>
              {COLUMNS.map(([name, help]) => (
                <TableRow key={name}>
                  <TableCell sx={{ fontWeight: 600, width: '34%' }}>{name}</TableCell>
                  <TableCell>{help}</TableCell>
                </TableRow>
              ))}
            </TableBody>
          </Table>
        </AccordionDetails>
      </Accordion>
    </>
  )
}
