import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useEffect } from 'react'
import { Box, CircularProgress } from '@mui/material'
import { authApi } from '../api/endpoints'
import { setUnauthorizedHandler } from '../api/http'
import type { Role } from '../api/types'
import { signedOut, userLoaded } from '../store/authSlice'
import { useAppDispatch, useAppSelector } from '../store/store'

/** Restores the session from the stored token and guards routes (optionally by role). */
export function ProtectedRoute({ roles }: { roles?: Role[] }) {
  const dispatch = useAppDispatch()
  const location = useLocation()
  const { user, token } = useAppSelector((s) => s.auth)

  useEffect(() => {
    setUnauthorizedHandler(() => dispatch(signedOut()))
  }, [dispatch])

  useEffect(() => {
    if (token && !user) {
      authApi
        .me()
        .then((me) => dispatch(userLoaded(me)))
        .catch(() => dispatch(signedOut()))
    }
  }, [token, user, dispatch])

  if (!token) {
    return <Navigate to="/login" replace state={{ from: location.pathname }} />
  }
  if (!user) {
    return (
      <Box sx={{ display: 'grid', placeItems: 'center', height: '100vh' }}>
        <CircularProgress />
      </Box>
    )
  }
  if (roles && !roles.includes(user.role)) {
    return <Navigate to="/" replace />
  }
  return <Outlet />
}
