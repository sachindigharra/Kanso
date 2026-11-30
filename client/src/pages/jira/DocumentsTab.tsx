import {
  Alert,
  Box,
  Button,
  IconButton,
  Link,
  Paper,
  Table,
  TableBody,
  TableCell,
  TableContainer,
  TableHead,
  TableRow,
  TextField,
  Tooltip,
  Typography,
} from '@mui/material'
import DownloadIcon from '@mui/icons-material/Download'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { downloadFile, itemApi } from '../../api/endpoints'
import { errorMessage } from '../../api/http'
import { DOC_TYPES, type DocType } from '../../api/types'
import { EnumSelect, formatDateTime, label } from '../../components/ui'
import { useToast } from '../../components/Toast'

function formatSize(bytes?: number) {
  if (bytes === undefined || bytes === null) return '-'
  return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))} KB` : `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

export function DocumentsTab({ jiraId, canEdit }: { jiraId: number; canEdit: boolean }) {
  const toast = useToast()
  const queryClient = useQueryClient()
  const fileInput = useRef<HTMLInputElement>(null)
  const [docType, setDocType] = useState<DocType>('FSD')
  const [link, setLink] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [error, setError] = useState<string | null>(null)

  const documents = useQuery({ queryKey: ['jira', jiraId, 'documents'], queryFn: () => itemApi.documents(jiraId) })

  const add = useMutation({
    mutationFn: () => itemApi.addDocument(jiraId, { docType, link: link.trim() || undefined, file: file ?? undefined }),
    onSuccess: () => {
      setError(null)
      setLink('')
      setFile(null)
      if (fileInput.current) fileInput.current.value = ''
      toast('Document added')
      void queryClient.invalidateQueries({ queryKey: ['jira', jiraId, 'documents'] })
      void queryClient.invalidateQueries({ queryKey: ['audit'] })
    },
    onError: (e) => setError(errorMessage(e)),
  })

  async function download(id: number, name: string) {
    try {
      await downloadFile(`/documents/${id}/download`, name)
    } catch (e) {
      toast(errorMessage(e), 'error')
    }
  }

  return (
    <Box>
      {canEdit && (
        <Paper sx={{ p: 2, mb: 2, display: 'grid', gap: 2 }}>
          <Typography variant="subtitle2">Add a document (upload a file or paste a link)</Typography>
          {error && <Alert severity="error">{error}</Alert>}
          <Box sx={{ display: 'flex', gap: 2, flexWrap: 'wrap', alignItems: 'center' }}>
            <Box sx={{ width: 200 }}>
              <EnumSelect label="Type" value={docType} options={DOC_TYPES} onChange={setDocType} />
            </Box>
            <TextField label="Link (https://…)" value={link} disabled={file !== null} onChange={(e) => setLink(e.target.value)} sx={{ flex: 1, minWidth: 240 }} />
            <Button component="label" variant="outlined" disabled={link.trim() !== ''}>
              {file ? file.name : 'Choose file'}
              <input ref={fileInput} hidden type="file" onChange={(e) => setFile(e.target.files?.[0] ?? null)} />
            </Button>
            <Button variant="contained" disabled={add.isPending || (!file && !link.trim())} onClick={() => add.mutate()}>
              Add
            </Button>
          </Box>
        </Paper>
      )}
      <TableContainer component={Paper}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell>Type</TableCell>
              <TableCell>Name</TableCell>
              <TableCell>Size</TableCell>
              <TableCell>Added by</TableCell>
              <TableCell>Added</TableCell>
              <TableCell />
            </TableRow>
          </TableHead>
          <TableBody>
            {(documents.data ?? []).map((d) => (
              <TableRow key={d.id}>
                <TableCell>{label(d.docType)}</TableCell>
                <TableCell>
                  {d.externalUrl ? (
                    <Link href={d.externalUrl} target="_blank" rel="noopener noreferrer">
                      {d.name}
                    </Link>
                  ) : (
                    d.name
                  )}
                </TableCell>
                <TableCell>{d.uploadedFile ? formatSize(d.sizeBytes) : 'Link'}</TableCell>
                <TableCell>{d.uploadedBy ?? '-'}</TableCell>
                <TableCell>{formatDateTime(d.uploadedAt)}</TableCell>
                <TableCell align="right">
                  {d.uploadedFile && (
                    <Tooltip title="Download">
                      <IconButton size="small" onClick={() => download(d.id, d.name)} aria-label={`Download ${d.name}`}>
                        <DownloadIcon fontSize="small" />
                      </IconButton>
                    </Tooltip>
                  )}
                </TableCell>
              </TableRow>
            ))}
            {documents.data?.length === 0 && (
              <TableRow>
                <TableCell colSpan={6}>
                  <Typography color="text.secondary">No documents yet (TTD, WBS, FSD, deployment guide, lessons learned).</Typography>
                </TableCell>
              </TableRow>
            )}
          </TableBody>
        </Table>
      </TableContainer>
    </Box>
  )
}
