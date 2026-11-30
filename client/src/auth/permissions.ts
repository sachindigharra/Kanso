import type { Role } from '../api/types'

/** UI-level mirror of the server's role rules. The server remains the source of truth. */
export const can = {
  manage: (role?: Role) => role === 'ADMIN',
  editDesign: (role?: Role) => role === 'ADMIN' || role === 'BUSINESS_ANALYST',
  editDevelopment: (role?: Role) => role === 'ADMIN' || role === 'DEVELOPER',
  editTesting: (role?: Role) => role === 'ADMIN' || role === 'TESTER',
  manageOpenPoints: (role?: Role) => role === 'ADMIN' || role === 'BUSINESS_ANALYST',
  contribute: (role?: Role) => !!role && role !== 'VIEWER',
}
