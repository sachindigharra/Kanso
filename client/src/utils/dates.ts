/** Date helpers that work on yyyy-MM-dd and yyyy-MM strings in the user's local time zone. */

export const pad = (n: number) => String(n).padStart(2, '0')

export function toIso(date: Date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

/** Parses yyyy-MM-dd as a local date (new Date('2026-11-30') would be UTC and can shift the day). */
export function parseIso(iso: string) {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d)
}

export const todayIso = () => toIso(new Date())

export function addDays(iso: string, days: number) {
  const date = parseIso(iso)
  date.setDate(date.getDate() + days)
  return toIso(date)
}

/** Monday of the week containing the date. */
export function startOfWeek(iso: string) {
  const date = parseIso(iso)
  date.setDate(date.getDate() - ((date.getDay() + 6) % 7))
  return toIso(date)
}

export function currentMonth() {
  const now = new Date()
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}`
}

export function addMonths(month: string, n: number) {
  const [y, m] = month.split('-').map(Number)
  const date = new Date(y, m - 1 + n, 1)
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}`
}

export function formatLongDate(iso: string) {
  return parseIso(iso).toLocaleDateString(undefined, { weekday: 'long', day: 'numeric', month: 'long', year: 'numeric' })
}

export function formatShortDate(iso: string) {
  return parseIso(iso).toLocaleDateString(undefined, { day: 'numeric', month: 'short' })
}

export function formatWeekday(iso: string) {
  return parseIso(iso).toLocaleDateString(undefined, { weekday: 'short' })
}

export function monthLabel(month: string) {
  const [y, m] = month.split('-').map(Number)
  return new Date(y, m - 1, 1).toLocaleDateString(undefined, { month: 'long', year: 'numeric' })
}

export function shortMonthLabel(month: string) {
  const [y, m] = month.split('-').map(Number)
  return new Date(y, m - 1, 1).toLocaleDateString(undefined, { month: 'short', year: '2-digit' })
}

export function formatTime(instant: string) {
  return new Date(instant).toLocaleTimeString(undefined, { hour: '2-digit', minute: '2-digit' })
}

/** "Today", "Yesterday" or null. */
export function relativeDay(iso: string) {
  const today = todayIso()
  if (iso === today) return 'Today'
  if (iso === addDays(today, -1)) return 'Yesterday'
  return null
}

/** Whole days between an ISO date and today (0 = today). */
export function daysSince(iso: string) {
  const diff = parseIso(todayIso()).getTime() - parseIso(iso).getTime()
  return Math.round(diff / 86_400_000)
}
