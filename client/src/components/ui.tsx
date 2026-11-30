import {
  Avatar,
  Box,
  Chip,
  LinearProgress,
  MenuItem,
  Paper,
  Skeleton,
  TableBody,
  TableCell,
  TableRow,
  TextField,
  Tooltip,
  Typography,
  alpha,
  darken,
  lighten,
  useTheme,
  type SxProps,
  type Theme,
} from '@mui/material'
import type { ReactNode } from 'react'
import type { Phase, Priority } from '../api/types'
import { AVATAR_COLORS, PHASE_COLORS, PRIORITY_COLORS, STATUS_COLORS, stla } from '../design/colors'

// ---------- formatting ----------

const ACRONYMS = new Set(['uat', 'ttd', 'wbs', 'fsd'])

export function label(value?: string | null) {
  if (!value) return '-'
  const text = value
    .toLowerCase()
    .split('_')
    .map((word) => (ACRONYMS.has(word) ? word.toUpperCase() : word))
    .join(' ')
  return text.charAt(0).toUpperCase() + text.slice(1)
}

export function formatDate(value?: string | null) {
  return value ? new Date(value).toLocaleDateString() : '-'
}

export function formatDateTime(value?: string | null) {
  return value ? new Date(value).toLocaleString() : '-'
}

/** Drops empty strings so optional fields are omitted instead of sent as "". */
export function clean<T extends Record<string, unknown>>(values: T): Partial<T> {
  return Object.fromEntries(Object.entries(values).filter(([, v]) => v !== '' && v !== undefined)) as Partial<T>
}

export function toNumber(value: string): number | undefined {
  return value.trim() === '' ? undefined : Number(value)
}

// ---------- chips ----------

/** Soft tinted background with a darker label; readable in both light and dark mode. */
function useSoftColors(color: string) {
  const dark = useTheme().palette.mode === 'dark'
  return { bgcolor: alpha(color, dark ? 0.24 : 0.14), color: dark ? lighten(color, 0.5) : darken(color, 0.35) }
}

export function SoftChip({ text, color, dot }: { text: ReactNode; color: string; dot?: boolean }) {
  const soft = useSoftColors(color)
  return (
    <Chip
      size="small"
      label={text}
      icon={
        dot ? (
          <Box component="span" sx={{ width: 8, height: 8, borderRadius: '50%', bgcolor: color, ml: '8px !important' }} />
        ) : undefined
      }
      sx={{ ...soft, fontWeight: 600, '& .MuiChip-icon': { mr: -0.25 } }}
    />
  )
}

export function PhaseChip({ phase }: { phase: Phase }) {
  return <SoftChip text={label(phase)} color={PHASE_COLORS[phase]} />
}

export function PriorityChip({ priority }: { priority: Priority }) {
  return <SoftChip dot text={label(priority)} color={PRIORITY_COLORS[priority]} />
}

/** Any workflow status (design, review, testing, validation...). Pass color to override the default. */
export function StatusChip({ status, color }: { status?: string | null; color?: string }) {
  if (!status) {
    return (
      <Typography variant="body2" color="text.secondary">
        -
      </Typography>
    )
  }
  return <SoftChip text={label(status)} color={color ?? STATUS_COLORS[status] ?? stla.grey500} />
}

// ---------- people and progress ----------

export function initials(name?: string | null) {
  const parts = (name ?? '').trim().split(/\s+/).filter(Boolean)
  if (parts.length === 0) return '?'
  return (parts[0][0] + (parts.length > 1 ? parts[parts.length - 1][0] : '')).toUpperCase()
}

export function UserAvatar({
  name,
  size = 32,
  tooltip = true,
  title,
}: {
  name?: string | null
  size?: number
  tooltip?: boolean
  title?: string
}) {
  let hash = 0
  for (const ch of name ?? '') hash = (hash * 31 + ch.charCodeAt(0)) >>> 0
  const avatar = (
    <Avatar
      sx={{
        width: size,
        height: size,
        fontSize: size * 0.38,
        fontWeight: 700,
        color: stla.white,
        bgcolor: name ? AVATAR_COLORS[hash % AVATAR_COLORS.length] : 'action.disabledBackground',
      }}
    >
      {initials(name)}
    </Avatar>
  )
  return tooltip ? <Tooltip title={title ?? name ?? 'Unassigned'}>{avatar}</Tooltip> : avatar
}

export function ProgressBar({ value, minWidth = 110, showLabel = true }: { value: number; minWidth?: number; showLabel?: boolean }) {
  const theme = useTheme()
  const percent = Math.max(0, Math.min(100, value))
  const color = percent >= 100 ? theme.palette.success.main : theme.palette.primary.main
  return (
    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, minWidth }}>
      <LinearProgress
        variant="determinate"
        value={percent}
        sx={{ flex: 1, height: 8, bgcolor: alpha(color, 0.16), '& .MuiLinearProgress-bar': { bgcolor: color, borderRadius: 999 } }}
      />
      {showLabel && (
        <Typography variant="caption" sx={{ width: 38, textAlign: 'right', fontWeight: 600 }}>
          {percent}%
        </Typography>
      )}
    </Box>
  )
}

// ---------- layout blocks ----------

export function PageHeader({ title, subtitle, actions }: { title: ReactNode; subtitle?: ReactNode; actions?: ReactNode }) {
  return (
    <Box
      sx={{
        display: 'flex',
        flexDirection: { xs: 'column', sm: 'row' },
        alignItems: { xs: 'flex-start', sm: 'center' },
        justifyContent: 'space-between',
        gap: 2,
        mb: 3,
      }}
    >
      <Box sx={{ minWidth: 0 }}>
        <Typography variant="h5" component="h1">
          {title}
        </Typography>
        {subtitle && (
          <Typography variant="body2" color="text.secondary" sx={{ mt: 0.25 }}>
            {subtitle}
          </Typography>
        )}
      </Box>
      {actions && <Box sx={{ display: 'flex', gap: 1, alignItems: 'center', flexWrap: 'wrap' }}>{actions}</Box>}
    </Box>
  )
}

export function StatCard({
  title,
  value,
  color,
  icon,
  hint,
}: {
  title: string
  value: ReactNode
  color?: string
  icon?: ReactNode
  hint?: ReactNode
}) {
  const theme = useTheme()
  const accent = color ?? theme.palette.primary.main
  const dark = theme.palette.mode === 'dark'
  return (
    <Paper sx={{ p: 2.25, height: '100%', display: 'flex', alignItems: 'center', gap: 2 }}>
      {icon && (
        <Box
          sx={{
            width: 46,
            height: 46,
            flexShrink: 0,
            borderRadius: 3,
            display: 'grid',
            placeItems: 'center',
            bgcolor: alpha(accent, dark ? 0.24 : 0.14),
            color: dark ? lighten(accent, 0.5) : darken(accent, 0.2),
          }}
        >
          {icon}
        </Box>
      )}
      <Box sx={{ minWidth: 0 }}>
        <Typography variant="body2" color="text.secondary" sx={{ lineHeight: 1.3 }}>
          {title}
        </Typography>
        <Typography variant="h5" sx={{ lineHeight: 1.25 }}>
          {value}
        </Typography>
        {hint && (
          <Typography variant="caption" color="text.secondary">
            {hint}
          </Typography>
        )}
      </Box>
    </Paper>
  )
}

/** A card with an optional heading row. Use padded={false} to let a table touch the edges. */
export function Section({
  title,
  subtitle,
  actions,
  children,
  sx,
  padded = true,
}: {
  title?: ReactNode
  subtitle?: ReactNode
  actions?: ReactNode
  children: ReactNode
  sx?: SxProps<Theme>
  padded?: boolean
}) {
  return (
    <Paper sx={sx}>
      {(title || actions) && (
        <Box sx={{ px: 2.5, pt: 2, pb: 0.5, display: 'flex', alignItems: 'center', justifyContent: 'space-between', gap: 1 }}>
          <Box>
            {title && (
              <Typography variant="subtitle1" component="h2">
                {title}
              </Typography>
            )}
            {subtitle && (
              <Typography variant="caption" color="text.secondary">
                {subtitle}
              </Typography>
            )}
          </Box>
          {actions}
        </Box>
      )}
      <Box sx={{ p: padded ? 2.5 : 0, pt: padded && title ? 1.5 : padded ? 2.5 : 0 }}>{children}</Box>
    </Paper>
  )
}

export function EmptyState({ icon, title, description, action }: { icon?: ReactNode; title: string; description?: ReactNode; action?: ReactNode }) {
  return (
    <Box sx={{ py: 6, px: 2, textAlign: 'center', color: 'text.secondary' }}>
      {icon && <Box sx={{ mb: 1.5, '& svg': { fontSize: 44, opacity: 0.6 } }}>{icon}</Box>}
      <Typography variant="subtitle1" color="text.primary">
        {title}
      </Typography>
      {description && (
        <Typography variant="body2" sx={{ mt: 0.5, maxWidth: 440, mx: 'auto' }}>
          {description}
        </Typography>
      )}
      {action && <Box sx={{ mt: 2 }}>{action}</Box>}
    </Box>
  )
}

/** Placeholder rows shown while a table loads. */
export function TableSkeleton({ rows = 6, columns }: { rows?: number; columns: number }) {
  return (
    <TableBody>
      {Array.from({ length: rows }, (_, r) => (
        <TableRow key={r}>
          {Array.from({ length: columns }, (_, c) => (
            <TableCell key={c}>
              <Skeleton variant="text" width={c === 0 ? '70%' : '55%'} />
            </TableCell>
          ))}
        </TableRow>
      ))}
    </TableBody>
  )
}

// ---------- form helpers ----------

interface EnumSelectProps<T extends string> {
  label: string
  value: T | ''
  options: readonly T[]
  onChange: (value: T) => void
  disabled?: boolean
  allowEmpty?: string
}

export function EnumSelect<T extends string>({ label: title, value, options, onChange, disabled, allowEmpty }: EnumSelectProps<T>) {
  return (
    <TextField select label={title} value={value} disabled={disabled} onChange={(e) => onChange(e.target.value as T)}>
      {allowEmpty !== undefined && <MenuItem value="">{allowEmpty}</MenuItem>}
      {options.map((option) => (
        <MenuItem key={option} value={option}>
          {label(option)}
        </MenuItem>
      ))}
    </TextField>
  )
}

export function DateField({
  label: title,
  value,
  onChange,
  disabled,
}: {
  label: string
  value: string
  onChange: (value: string) => void
  disabled?: boolean
}) {
  return (
    <TextField
      type="date"
      label={title}
      value={value}
      disabled={disabled}
      onChange={(e) => onChange(e.target.value)}
      slotProps={{ inputLabel: { shrink: true } }}
    />
  )
}
