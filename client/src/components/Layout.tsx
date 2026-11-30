import {
  AppBar,
  Badge,
  Box,
  Chip,
  Divider,
  Drawer,
  IconButton,
  List,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Menu,
  MenuItem,
  TextField,
  Toolbar,
  Tooltip,
  Typography,
} from '@mui/material'
import AccountCircle from '@mui/icons-material/AccountCircle'
import AssignmentIcon from '@mui/icons-material/Assignment'
import DashboardIcon from '@mui/icons-material/Dashboard'
import EventRepeatIcon from '@mui/icons-material/EventRepeat'
import GroupIcon from '@mui/icons-material/Group'
import HistoryIcon from '@mui/icons-material/History'
import InsightsIcon from '@mui/icons-material/Insights'
import NotificationsIcon from '@mui/icons-material/Notifications'
import { useQuery } from '@tanstack/react-query'
import { useState, type ReactElement } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { jiraApi, notificationApi } from '../api/endpoints'
import type { Role } from '../api/types'
import { signedOut } from '../store/authSlice'
import { useAppDispatch, useAppSelector } from '../store/store'
import { monthSelected } from '../store/uiSlice'
import { label } from './ui'

const DRAWER_WIDTH = 230

interface NavItem {
  to: string
  text: string
  icon: ReactElement
  roles?: Role[]
}

const NAV: NavItem[] = [
  { to: '/', text: 'Dashboard', icon: <DashboardIcon /> },
  { to: '/jiras', text: 'Jira', icon: <AssignmentIcon /> },
  { to: '/performance', text: 'Performance', icon: <InsightsIcon /> },
  { to: '/months', text: 'Month transition', icon: <EventRepeatIcon />, roles: ['ADMIN'] },
  { to: '/team', text: 'Team & projects', icon: <GroupIcon />, roles: ['ADMIN'] },
  { to: '/audit', text: 'Audit log', icon: <HistoryIcon />, roles: ['ADMIN'] },
]

export function Layout() {
  const dispatch = useAppDispatch()
  const navigate = useNavigate()
  const user = useAppSelector((s) => s.auth.user)
  const month = useAppSelector((s) => s.ui.month)
  const [menuAnchor, setMenuAnchor] = useState<HTMLElement | null>(null)

  const months = useQuery({ queryKey: ['months'], queryFn: jiraApi.months })
  const unread = useQuery({
    queryKey: ['notifications', 'unread'],
    queryFn: notificationApi.unreadCount,
    refetchInterval: 30_000,
  })

  return (
    <Box sx={{ display: 'flex' }}>
      <AppBar position="fixed" color="inherit" elevation={0} sx={{ zIndex: (t) => t.zIndex.drawer + 1, borderBottom: 1, borderColor: 'divider' }}>
        <Toolbar sx={{ gap: 2 }}>
          <Typography variant="h6" color="primary" sx={{ flexGrow: 1 }}>
            Kanso
            <Typography component="span" variant="body2" color="text.secondary" sx={{ ml: 1 }}>
              Smart Delivery Management
            </Typography>
          </Typography>
          <TextField
            select
            label="Month"
            value={month}
            onChange={(e) => dispatch(monthSelected(e.target.value))}
            sx={{ width: 160 }}
          >
            <MenuItem value="">All months</MenuItem>
            {(months.data ?? []).map((m) => (
              <MenuItem key={m} value={m}>
                {m}
              </MenuItem>
            ))}
          </TextField>
          <Tooltip title="Notifications">
            <IconButton onClick={() => navigate('/notifications')}>
              <Badge badgeContent={unread.data?.count ?? 0} color="error">
                <NotificationsIcon />
              </Badge>
            </IconButton>
          </Tooltip>
          <Chip size="small" label={label(user?.role)} />
          <IconButton onClick={(e) => setMenuAnchor(e.currentTarget)} aria-label="Account menu">
            <AccountCircle />
          </IconButton>
          <Menu anchorEl={menuAnchor} open={menuAnchor !== null} onClose={() => setMenuAnchor(null)}>
            <MenuItem disabled>{user?.name}</MenuItem>
            <MenuItem disabled>{user?.email}</MenuItem>
            <Divider />
            <MenuItem
              onClick={() => {
                setMenuAnchor(null)
                dispatch(signedOut())
                navigate('/login')
              }}
            >
              Sign out
            </MenuItem>
          </Menu>
        </Toolbar>
      </AppBar>
      <Drawer
        variant="permanent"
        sx={{ width: DRAWER_WIDTH, '& .MuiDrawer-paper': { width: DRAWER_WIDTH, boxSizing: 'border-box' } }}
      >
        <Toolbar />
        <List sx={{ p: 1 }}>
          {NAV.filter((item) => !item.roles || (user && item.roles.includes(user.role))).map((item) => (
            <ListItemButton
              key={item.to}
              component={NavLink}
              to={item.to}
              end={item.to === '/'}
              sx={{ borderRadius: 1, '&.active': { bgcolor: 'action.selected', color: 'primary.main' } }}
            >
              <ListItemIcon sx={{ minWidth: 36, color: 'inherit' }}>{item.icon}</ListItemIcon>
              <ListItemText primary={item.text} />
            </ListItemButton>
          ))}
        </List>
      </Drawer>
      <Box component="main" sx={{ flexGrow: 1, p: 3, minWidth: 0 }}>
        <Toolbar />
        <Outlet />
      </Box>
    </Box>
  )
}
