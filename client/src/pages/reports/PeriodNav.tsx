import { Box, Button, IconButton, Paper, Tooltip, Typography } from '@mui/material'
import ChevronLeftRounded from '@mui/icons-material/ChevronLeftRounded'
import ChevronRightRounded from '@mui/icons-material/ChevronRightRounded'
import PrintOutlined from '@mui/icons-material/PrintOutlined'
import type { ReactNode } from 'react'

/** Previous / next period switcher shared by the daily, weekly and monthly views. */
export function PeriodNav({
  title,
  subtitle,
  onPrev,
  onNext,
  onToday,
  todayLabel,
  extra,
}: {
  title: string
  subtitle?: string
  onPrev: () => void
  onNext: () => void
  onToday: () => void
  todayLabel: string
  extra?: ReactNode
}) {
  return (
    <Paper sx={{ p: 1.5, mb: 2.5, display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }} className="no-print">
      <IconButton onClick={onPrev} aria-label="Previous period">
        <ChevronLeftRounded />
      </IconButton>
      <Box sx={{ minWidth: { sm: 260 }, textAlign: 'center' }}>
        <Typography variant="subtitle1">{title}</Typography>
        {subtitle && (
          <Typography variant="caption" color="text.secondary">
            {subtitle}
          </Typography>
        )}
      </Box>
      <IconButton onClick={onNext} aria-label="Next period">
        <ChevronRightRounded />
      </IconButton>
      <Button onClick={onToday}>{todayLabel}</Button>
      {extra}
      <Box sx={{ flexGrow: 1 }} />
      <Tooltip title="Print this report">
        <IconButton onClick={() => window.print()} aria-label="Print report">
          <PrintOutlined />
        </IconButton>
      </Tooltip>
    </Paper>
  )
}
