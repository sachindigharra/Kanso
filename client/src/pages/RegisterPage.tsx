import { Alert, Box, Button, Link, Paper, TextField, Typography } from '@mui/material'
import { useState, type FormEvent } from 'react'
import { Link as RouterLink } from 'react-router-dom'
import { authApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import type { RegistrationResult } from '../api/types'
import { AuthLayout } from '../components/AuthLayout'

export function RegisterPage() {
  const [form, setForm] = useState({ name: '', email: '', password: '', confirm: '' })
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [result, setResult] = useState<RegistrationResult | null>(null)

  const mismatch = form.confirm !== '' && form.confirm !== form.password
  const set = (key: keyof typeof form, value: string) => setForm((f) => ({ ...f, [key]: value }))

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (form.password !== form.confirm) {
      setError('The passwords do not match')
      return
    }
    setBusy(true)
    setError(null)
    try {
      setResult(await authApi.register({ name: form.name.trim(), email: form.email.trim(), password: form.password }))
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setBusy(false)
    }
  }

  return (
    <AuthLayout>
      <Paper component="form" onSubmit={submit} sx={{ p: { xs: 3, sm: 4.5 }, width: '100%', maxWidth: 440, display: 'grid', gap: 2.25 }}>
        <Box>
          <Typography variant="h5">Create your account</Typography>
          <Typography variant="body2" color="text.secondary">
            New accounts start with read-only (Viewer) access. An administrator can grant more.
          </Typography>
        </Box>
        {result ? (
          <>
            <Alert severity={result.status === 'PENDING' ? 'info' : 'success'}>{result.message}</Alert>
            <Button component={RouterLink} to="/login" variant="contained" size="large">
              Back to sign in
            </Button>
          </>
        ) : (
          <>
            {error && <Alert severity="error">{error}</Alert>}
            <TextField label="Full name" value={form.name} onChange={(e) => set('name', e.target.value)} autoComplete="name" autoFocus required />
            <TextField label="Work email" type="email" value={form.email} onChange={(e) => set('email', e.target.value)} autoComplete="email" required />
            <TextField
              label="Password"
              type="password"
              helperText="8 to 72 characters"
              value={form.password}
              onChange={(e) => set('password', e.target.value)}
              autoComplete="new-password"
              slotProps={{ htmlInput: { minLength: 8, maxLength: 72 } }}
              required
            />
            <TextField
              label="Confirm password"
              type="password"
              value={form.confirm}
              onChange={(e) => set('confirm', e.target.value)}
              error={mismatch}
              helperText={mismatch ? 'The passwords do not match' : ' '}
              autoComplete="new-password"
              required
            />
            <Button type="submit" variant="contained" size="large" disabled={busy || mismatch}>
              {busy ? 'Creating account...' : 'Create account'}
            </Button>
            <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'center' }}>
              Already registered?{' '}
              <Link component={RouterLink} to="/login" underline="hover" sx={{ fontWeight: 600 }}>
                Sign in
              </Link>
            </Typography>
          </>
        )}
      </Paper>
    </AuthLayout>
  )
}
