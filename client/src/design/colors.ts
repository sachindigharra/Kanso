import { darken, lighten } from '@mui/material/styles'
import type { Phase, Priority } from '../api/types'

/**
 * Official Stellantis visual identity tokens. Every colour in the UI comes from this object or is a tint/shade
 * of it derived at runtime (lighten, darken, alpha). Do not add other colours.
 */
export const stla = {
  blue: '#243782',
  navy: '#002855',
  blue2: '#1d428a',
  lightBlue: '#c3d7ee',
  burntOrange: '#d45d00',
  tangerine: '#e94e24',
  mint: '#43aaa0',
  orange: '#eca935',
  anthracite: '#282b34',
  white: '#ffffff',
  black: '#000000',
  grey50: '#f5f5f5',
  grey100: '#eeeeee',
  grey300: '#cccccc',
  grey500: '#999999',
  grey700: '#666666',
  grey900: '#333333',
} as const

/** Phases run from cool (design) to warm (testing, UAT) to green (shipped). */
export const PHASE_COLORS: Record<Phase, string> = {
  DESIGN: lighten(stla.blue, 0.45),
  DEVELOPMENT: stla.blue,
  TESTING: stla.orange,
  UAT: stla.burntOrange,
  READY_FOR_DEPLOYMENT: stla.mint,
  DEPLOYED: darken(stla.mint, 0.3),
  CLOSED: stla.grey500,
}

export const PRIORITY_COLORS: Record<Priority, string> = {
  LOW: stla.grey500,
  MEDIUM: lighten(stla.blue, 0.3),
  HIGH: stla.orange,
  CRITICAL: stla.tangerine,
}

/** Colours for workflow, review, test, validation and account statuses. */
export const STATUS_COLORS: Record<string, string> = {
  NOT_STARTED: stla.grey500,
  PENDING: stla.grey500,
  INACTIVE: stla.grey500,
  IN_PROGRESS: stla.blue2,
  IN_REVIEW: stla.blue2,
  ON_HOLD: stla.orange,
  OPEN: stla.orange,
  COMPLETED: stla.mint,
  APPROVED: stla.mint,
  PASSED: stla.mint,
  VALIDATED: stla.mint,
  RESOLVED: stla.mint,
  ACTIVE: stla.mint,
  FAILED: stla.tangerine,
  REJECTED: stla.tangerine,
}

export const AVATAR_COLORS = [
  stla.blue,
  stla.blue2,
  stla.navy,
  stla.burntOrange,
  darken(stla.mint, 0.25),
  stla.anthracite,
  lighten(stla.blue, 0.2),
  darken(stla.orange, 0.2),
]

/** Series colours for charts, in order of use. */
export const CHART_COLORS = [stla.blue, stla.mint, stla.orange, stla.tangerine, stla.blue2, stla.burntOrange]
