import { useTheme } from '@mui/material'

/** Shared Recharts styling so axes, grids and tooltips follow the light/dark theme. */
export function useChartTheme() {
  const theme = useTheme()
  return {
    tick: { fill: theme.palette.text.secondary, fontSize: 11 },
    grid: theme.palette.divider,
    tooltip: {
      contentStyle: {
        background: theme.palette.background.paper,
        border: `1px solid ${theme.palette.divider}`,
        borderRadius: 8,
        color: theme.palette.text.primary,
        fontSize: 12,
      },
      itemStyle: { color: theme.palette.text.primary },
      labelStyle: { color: theme.palette.text.secondary, fontWeight: 600 },
    },
    legend: { fontSize: 12 },
  }
}
