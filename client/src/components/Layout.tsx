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
  alpha,
} from '@mui/material'
import CalendarMonthOutlined from '@mui/icons-material/CalendarMonthOutlined'
import DarkModeOutlined from '@mui/icons-material/DarkModeOutlined'
import DateRangeOutlined from '@mui/icons-material/DateRangeOutlined'
import EventRepeatOutlined from '@mui/icons-material/EventRepeatOutlined'
import GroupsOutlined from '@mui/icons-material/GroupsOutlined'
import HistoryOutlined from '@mui/icons-material/HistoryOutlined'
import InsightsOutlined from '@mui/icons-material/InsightsOutlined'
import LightModeOutlined from '@mui/icons-material/LightModeOutlined'
import LogoutOutlined from '@mui/icons-material/LogoutOutlined'
import MenuRounded from '@mui/icons-material/MenuRounded'
import NotificationsNoneOutlined from '@mui/icons-material/NotificationsNoneOutlined'
import SpaceDashboardOutlined from '@mui/icons-material/SpaceDashboardOutlined'
import TodayOutlined from '@mui/icons-material/TodayOutlined'
import UploadFileOutlined from '@mui/icons-material/UploadFileOutlined'
import ViewKanbanOutlined from '@mui/icons-material/ViewKanbanOutlined'
import { useQuery } from '@tanstack/react-query'
import { useState, type ReactElement } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { jiraApi, notificationApi, userApi } from '../api/endpoints'
import type { Role } from '../api/types'
import { stla } from '../design/colors'
import { signedOut } from '../store/authSlice'
import { useAppDispatch, useAppSelector } from '../store/store'
import { monthSelected } from '../store/uiSlice'
import { useThemeMode } from './ThemeMode'
import { UserAvatar, label } from './ui'
import { monthLabel } from '../utils/dates'

const DRAWER_WIDTH = 264

interface NavItem {
  to: string
  text: string
  icon: ReactElement
  end?: boolean
  badge?: number
}

interface NavGroup {
  title: string
  roles?: Role[]
  items: NavItem[]
}

function Brand() {
  return (
    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, px: 2.5, py: 2.5 }}>
      <Box
        sx={{
          width: 38,
          height: 38,
          borderRadius: 2.5,
          display: 'grid',
          placeItems: 'center',
          bgcolor: stla.blue,
          color: stla.white,
          boxShadow: `inset 0 0 0 1px ${alpha(stla.white, 0.25)}`,
        }}
      >
        <ViewKanbanOutlined fontSize="small" />
      </Box>
      <Box>
        <Typography variant="h6" sx={{ color: stla.white, lineHeight: 1.1 }}>
          Kanso
        </Typography>
        <Typography variant="caption" sx={{ color: alpha(stla.white, 0.6) }}>
          Delivery management
        </Typography>
      </Box>
    </Box>
  )
}

function Sidebar({ groups, onNavigate }: { groups: NavGroup[]; onNavigate?: () => void }) {
  return (
    <Box sx={{ bgcolor: stla.navy, color: alpha(stla.white, 0.8), height: '100%', display: 'flex', flexDirection: 'column' }}>
      <Brand />
      <Box sx={{ flex: 1, overflowY: 'auto', px: 1.5, pb: 2 }}>
        {groups.map((group) => (
          <Box key={group.title} sx={{ mb: 1.5 }}>
            <Typography variant="overline" sx={{ px: 1.5, color: alpha(stla.white, 0.5), letterSpacing: '0.08em' }}>
              {group.title}
            </Typography>
            <List disablePadding>
              {group.items.map((item) => (
                <ListItemButton
                  key={item.to}
                  component={NavLink}
                  to={item.to}
                  end={item.end}
                  onClick={onNavigate}
                  sx={{
                    borderRadius: 2,
                    mb: 0.25,
                    py: 0.9,
                    color: 'inherit',
                    '&:hover': { bgcolor: alpha(stla.white, 0.08) },
                    '&.active': {
                      bgcolor: alpha(stla.white, 0.14),
                      color: stla.white,
                      '& .MuiListItemIcon-root': { color: stla.orange },
                    },
                  }}
                >
                  <ListItemIcon sx={{ minWidth: 38, color: 'inherit' }}>{item.icon}</ListItemIcon>
                  <ListItemText primary={item.text} slotProps={{ primary: { sx: { fontSize: 13.5, fontWeight: 500 } } }} />
                  {item.badge ? (
                    <Chip size="small" label={item.badge} sx={{ height: 20, bgcolor: stla.tangerine, color: stla.white }} />
                  ) : null}
                </ListItemButton>
              ))}
            </List>
          </Box>
        ))}
      </Box>
    </Box>
  )
}

export function Layout() {
  const dispatch = useAppDispatch()
  const navigate = useNavigate()
  const { mode, toggle } = useThemeMode()
  const user = useAppSelector((s) => s.auth.user)
  const month = useAppSelector((s) => s.ui.month)
  const [mobileOpen, setMobileOpen] = useState(false)
  const [menuAnchor, setMenuAnchor] = useState<HTMLElement | null>(null)
  const admin = user?.role === 'ADMIN'

  const months = useQuery({ queryKey: ['months'], queryFn: jiraApi.months })
  const unread = useQuery({
    queryKey: ['notifications', 'unread'],
    queryFn: notificationApi.unreadCount,
    refetchInterval: 30_000,
  })
  const userCounts = useQuery({
    queryKey: ['users', 'counts'],
    queryFn: userApi.counts,
    enabled: admin,
    refetchInterval: 60_000,
  })

  const allGroups: NavGroup[] = [
    { title: 'Overview', items: [{ to: '/', text: 'Dashboard', icon: <SpaceDashboardOutlined fontSize="small" />, end: true }] },
    {
      title: 'Delivery',
      items: [
        { to: '/jiras', text: 'Jira tracker', icon: <ViewKanbanOutlined fontSize="small" /> },
        { to: '/performance', text: 'Team performance', icon: <InsightsOutlined fontSize="small" /> },
      ],
    },
    {
      title: 'Reports',
      items: [
        { to: '/reports/daily', text: 'Daily view', icon: <TodayOutlined fontSize="small" /> },
        { to: '/reports/weekly', text: 'Weekly view', icon: <DateRangeOutlined fontSize="small" /> },
        { to: '/reports/monthly', text: 'Monthly view', icon: <CalendarMonthOutlined fontSize="small" /> },
      ],
    },
    {
      title: 'Administration',
      roles: ['ADMIN'],
      items: [
        { to: '/import', text: 'Import Excel / CSV', icon: <UploadFileOutlined fontSize="small" /> },
        { to: '/months', text: 'Month transition', icon: <EventRepeatOutlined fontSize="small" /> },
        { to: '/team', text: 'Users & projects', icon: <GroupsOutlined fontSize="small" />, badge: userCounts.data?.pending },
        { to: '/audit', text: 'Audit log', icon: <HistoryOutlined fontSize="small" /> },
      ],
    },
  ]
  const groups = allGroups.filter((group) => !group.roles || (user && group.roles.includes(user.role)))

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh' }}>
      <Box component="nav" aria-label="Main navigation" sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 } }} className="no-print">
        <Drawer
          variant="temporary"
          open={mobileOpen}
          onClose={() => setMobileOpen(false)}
          ModalProps={{ keepMounted: true }}
          sx={{ display: { xs: 'block', md: 'none' }, '& .MuiDrawer-paper': { width: DRAWER_WIDTH } }}
        >
          <Sidebar groups={groups} onNavigate={() => setMobileOpen(false)} />
        </Drawer>
        <Drawer
          variant="permanent"
          open
          sx={{ display: { xs: 'none', md: 'block' }, '& .MuiDrawer-paper': { width: DRAWER_WIDTH } }}
        >
          <Sidebar groups={groups} />
        </Drawer>
      </Box>

      <Box sx={{ flexGrow: 1, minWidth: 0, display: 'flex', flexDirection: 'column' }}>
        <AppBar
          position="sticky"
          color="inherit"
          elevation={0}
          className="no-print"
          sx={{ bgcolor: 'background.paper', borderBottom: 1, borderColor: 'divider' }}
        >
          <Toolbar sx={{ gap: 1.5 }}>
            <IconButton edge="start" onClick={() => setMobileOpen(true)} sx={{ display: { md: 'none' } }} aria-label="Open navigation">
              <MenuRounded />
            </IconButton>
            <Box sx={{ flexGrow: 1 }} />
            <TextField
              select
              label="Month"
              value={month}
              onChange={(e) => dispatch(monthSelected(e.target.value))}
              sx={{ width: { xs: 130, sm: 180 } }}
            >
              <MenuItem value="">All months</MenuItem>
              {(months.data ?? []).map((m) => (
                <MenuItem key={m} value={m}>
                  {monthLabel(m)}
                </MenuItem>
              ))}
            </TextField>
            <Tooltip title={mode === 'dark' ? 'Switch to light mode' : 'Switch to dark mode'}>
              <IconButton onClick={toggle} aria-label="Toggle colour mode">
                {mode === 'dark' ? <LightModeOutlined /> : <DarkModeOutlined />}
              </IconButton>
            </Tooltip>
            <Tooltip title="Notifications">
              <IconButton onClick={() => navigate('/notifications')} aria-label="Notifications">
                <Badge badgeContent={unread.data?.count ?? 0} color="error">
                  <NotificationsNoneOutlined />
                </Badge>
              </IconButton>
            </Tooltip>
            <IconButton onClick={(e) => setMenuAnchor(e.currentTarget)} aria-label="Account menu" sx={{ p: 0.5 }}>
              <UserAvatar name={user?.name} size={34} tooltip={false} />
            </IconButton>
            <Menu anchorEl={menuAnchor} open={menuAnchor !== null} onClose={() => setMenuAnchor(null)}>
              <Box sx={{ px: 2, py: 1, minWidth: 220 }}>
                <Typography variant="subtitle2">{user?.name}</Typography>
                <Typography variant="caption" color="text.secondary" sx={{ display: 'block' }}>
                  {user?.email}
                </Typography>
                <Chip size="small" label={label(user?.role)} sx={{ mt: 0.75 }} />
              </Box>
              <Divider />
              <MenuItem
                onClick={() => {
                  setMenuAnchor(null)
                  dispatch(signedOut())
                  navigate('/login')
                }}
              >
                <ListItemIcon>
                  <LogoutOutlined fontSize="small" />
                </ListItemIcon>
                Sign out
              </MenuItem>
            </Menu>
          </Toolbar>
        </AppBar>
        <Box component="main" sx={{ flexGrow: 1, minWidth: 0, p: { xs: 2, md: 3.5 }, maxWidth: 1600, width: '100%', mx: 'auto' }}>
          <Outlet />
        </Box>
      </Box>
    </Box>
  )
}
