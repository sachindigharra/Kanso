import { Alert, Box, Button, Link, Paper, TextField, Typography } from '@mui/material'
import { useQuery } from '@tanstack/react-query'
import { useState, type FormEvent } from 'react'
import { Link as RouterLink, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { authApi } from '../api/endpoints'
import { errorMessage } from '../api/http'
import { AuthLayout } from '../components/AuthLayout'
import { signedIn } from '../store/authSlice'
import { useAppDispatch, useAppSelector } from '../store/store'

export function LoginPage() {
  const dispatch = useAppDispatch()
  const navigate = useNavigate()
  const location = useLocation()
  const token = useAppSelector((s) => s.auth.token)
  const options = useQuery({ queryKey: ['auth', 'options'], queryFn: authApi.options })
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  if (token) {
    return <Navigate to="/" replace />
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    setBusy(true)
    setError(null)
    try {
      const result = await authApi.login(email, password)
      dispatch(signedIn(result))
      navigate((location.state as { from?: string } | null)?.from ?? '/', { replace: true })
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
          <Typography variant="h5">Welcome back</Typography>
          <Typography variant="body2" color="text.secondary">
            Sign in to your Kanso workspace
          </Typography>
        </Box>
        {error && <Alert severity="error">{error}</Alert>}
        <TextField label="Email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="username" autoFocus required />
        <TextField
          label="Password"
          type="password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          autoComplete="current-password"
          required
        />
        <Button type="submit" variant="contained" size="large" disabled={busy}>
          {busy ? 'Signing in...' : 'Sign in'}
        </Button>
        {options.data?.registrationEnabled && (
          <Typography variant="body2" color="text.secondary" sx={{ textAlign: 'center' }}>
            New here?{' '}
            <Link component={RouterLink} to="/register" underline="hover" sx={{ fontWeight: 600 }}>
              Create an account
            </Link>
          </Typography>
        )}
      </Paper>
    </AuthLayout>
  )
}
