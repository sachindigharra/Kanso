import { Box, Typography, alpha } from '@mui/material'
import AssignmentTurnedInOutlined from '@mui/icons-material/AssignmentTurnedInOutlined'
import InsightsOutlined from '@mui/icons-material/InsightsOutlined'
import TimelineOutlined from '@mui/icons-material/TimelineOutlined'
import ViewKanbanOutlined from '@mui/icons-material/ViewKanbanOutlined'
import type { ReactNode } from 'react'
import { stla } from '../design/colors'

const FEATURES = [
  { icon: <AssignmentTurnedInOutlined />, text: 'One tracker for every Jira: owners, progress and blockers in one place' },
  { icon: <TimelineOutlined />, text: 'Daily updates and a full timeline for each Jira' },
  { icon: <InsightsOutlined />, text: 'Daily, weekly and monthly reports without Excel' },
]

/** Split-screen frame shared by the sign-in and sign-up pages. */
export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <Box sx={{ minHeight: '100vh', display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1.05fr 1fr' } }}>
      <Box
        sx={{
          display: { xs: 'none', md: 'flex' },
          flexDirection: 'column',
          justifyContent: 'space-between',
          p: 7,
          color: stla.white,
          background: `linear-gradient(150deg, ${stla.blue} 0%, ${stla.navy} 100%)`,
        }}
      >
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
          <Box sx={{ width: 42, height: 42, borderRadius: 2.5, display: 'grid', placeItems: 'center', bgcolor: alpha(stla.white, 0.16) }}>
            <ViewKanbanOutlined />
          </Box>
          <Typography variant="h5">Kanso</Typography>
        </Box>
        <Box>
          <Typography variant="h4" sx={{ maxWidth: 520, lineHeight: 1.25 }}>
            Delivery tracking your team will actually keep up to date
          </Typography>
          <Box sx={{ mt: 4, display: 'grid', gap: 2.5, maxWidth: 520 }}>
            {FEATURES.map((feature) => (
              <Box key={feature.text} sx={{ display: 'flex', gap: 2, alignItems: 'flex-start' }}>
                <Box sx={{ color: stla.orange, mt: 0.25 }}>{feature.icon}</Box>
                <Typography sx={{ color: alpha(stla.white, 0.86) }}>{feature.text}</Typography>
              </Box>
            ))}
          </Box>
        </Box>
        <Typography variant="caption" sx={{ color: alpha(stla.white, 0.6) }}>
          Smart Delivery Management Platform
        </Typography>
      </Box>
      <Box sx={{ display: 'grid', placeItems: 'center', p: { xs: 2, sm: 4 } }}>{children}</Box>
    </Box>
  )
}
