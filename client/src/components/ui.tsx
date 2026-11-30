import { Box, Chip, MenuItem, Paper, TextField, Typography, type ChipProps } from '@mui/material'
import type { ReactNode } from 'react'
import type { Phase, Priority } from '../api/types'

export function label(value?: string | null) {
  if (!value) return '-'
  const text = value.replace(/_/g, ' ').toLowerCase()
  return text.charAt(0).toUpperCase() + text.slice(1)
}

export function formatDate(value?: string | null) {
  return value ? new Date(value).toLocaleDateString() : '-'
}

export function formatDateTime(value?: string | null) {
  return value ? new Date(value).toLocaleString() : '-'
}

const PHASE_COLORS: Record<Phase, ChipProps['color']> = {
  DESIGN: 'info',
  DEVELOPMENT: 'primary',
  TESTING: 'warning',
  UAT: 'secondary',
  READY_FOR_DEPLOYMENT: 'secondary',
  DEPLOYED: 'success',
  CLOSED: 'default',
}

const PRIORITY_COLORS: Record<Priority, ChipProps['color']> = {
  LOW: 'default',
  MEDIUM: 'info',
  HIGH: 'warning',
  CRITICAL: 'error',
}

export function PhaseChip({ phase }: { phase: Phase }) {
  return <Chip size="small" label={label(phase)} color={PHASE_COLORS[phase]} />
}

export function PriorityChip({ priority }: { priority: Priority }) {
  return <Chip size="small" variant="outlined" label={label(priority)} color={PRIORITY_COLORS[priority]} />
}

export function StatCard({ title, value, color }: { title: string; value: ReactNode; color?: string }) {
  return (
    <Paper sx={{ p: 2, height: '100%' }}>
      <Typography variant="body2" color="text.secondary">
        {title}
      </Typography>
      <Typography variant="h4" sx={{ color, fontWeight: 600 }}>
        {value}
      </Typography>
    </Paper>
  )
}

export function PageHeader({ title, actions }: { title: string; actions?: ReactNode }) {
  return (
    <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'space-between', mb: 2, gap: 2, flexWrap: 'wrap' }}>
      <Typography variant="h5">{title}</Typography>
      <Box sx={{ display: 'flex', gap: 1, alignItems: 'center' }}>{actions}</Box>
    </Box>
  )
}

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
    <TextField
      select
      label={title}
      value={value}
      disabled={disabled}
      onChange={(e) => onChange(e.target.value as T)}
    >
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

/** Drops empty strings so optional fields are omitted instead of sent as "". */
export function clean<T extends Record<string, unknown>>(values: T): Partial<T> {
  return Object.fromEntries(Object.entries(values).filter(([, v]) => v !== '' && v !== undefined)) as Partial<T>
}

export function toNumber(value: string): number | undefined {
  return value.trim() === '' ? undefined : Number(value)
}
