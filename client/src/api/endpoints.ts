import { http } from './http'
import type {
  AuditEntry,
  BaStats,
  CarryForwardResult,
  DailyReport,
  DeveloperStats,
  DocType,
  DocumentItem,
  ImportReport,
  Item,
  Jira,
  JiraDetailsInput,
  JiraFilters,
  MonthlyReport,
  NotificationItem,
  Phase,
  Project,
  ProjectDashboard,
  RegistrationResult,
  Role,
  TesterStats,
  TimeEntry,
  TimelineItem,
  User,
  UserCounts,
  UserStatus,
  WeeklyReport,
  WorklogEdit,
  WorklogEntry,
  WorklogInput,
} from './types'

const data = <T>(promise: Promise<{ data: T }>) => promise.then((r) => r.data)

export const authApi = {
  login: (email: string, password: string) =>
    data<{ token: string; user: User }>(http.post('/auth/login', { email, password })),
  me: () => data<User>(http.get('/auth/me')),
  register: (body: { name: string; email: string; password: string }) =>
    data<RegistrationResult>(http.post('/auth/register', body)),
  options: () => data<{ registrationEnabled: boolean }>(http.get('/auth/options')),
}

export const userApi = {
  list: (includeInactive = false) => data<User[]>(http.get('/users', { params: { includeInactive } })),
  counts: () => data<UserCounts>(http.get('/users/counts')),
  create: (body: { name: string; email: string; password: string; role: Role }) =>
    data<User>(http.post('/users', body)),
  update: (id: number, body: { name?: string; role?: Role; status?: UserStatus; password?: string }) =>
    data<User>(http.put(`/users/${id}`, body)),
  reject: (id: number) => http.delete(`/users/${id}`),
}

export const projectApi = {
  list: () => data<Project[]>(http.get('/projects')),
  create: (body: { name: string; description?: string }) => data<Project>(http.post('/projects', body)),
}

export const jiraApi = {
  list: (filters: JiraFilters = {}) => data<Jira[]>(http.get('/jiras', { params: filters })),
  get: (id: number) => data<Jira>(http.get(`/jiras/${id}`)),
  create: (body: JiraDetailsInput) => data<Jira>(http.post('/jiras', body)),
  update: (id: number, body: JiraDetailsInput) => data<Jira>(http.put(`/jiras/${id}`, body)),
  assign: (id: number, body: { baId?: number | null; developerId?: number | null; testerId?: number | null }) =>
    data<Jira>(http.put(`/jiras/${id}/assignment`, body)),
  updateDesign: (id: number, body: Partial<Jira>) => data<Jira>(http.put(`/jiras/${id}/design`, body)),
  updateDevelopment: (id: number, body: Partial<Jira>) => data<Jira>(http.put(`/jiras/${id}/development`, body)),
  updateTesting: (id: number, body: Partial<Jira>) => data<Jira>(http.put(`/jiras/${id}/testing`, body)),
  transition: (id: number, targetPhase: Phase) =>
    data<Jira>(http.post(`/jiras/${id}/transition`, { targetPhase })),
  audit: (id: number) => data<AuditEntry[]>(http.get(`/jiras/${id}/audit`)),
  months: () => data<string[]>(http.get('/months')),
  carryForward: (fromMonth: string, toMonth: string) =>
    data<CarryForwardResult>(http.post('/months/carry-forward', { fromMonth, toMonth })),
}

export const itemApi = {
  openPoints: (id: number) => data<Item[]>(http.get(`/jiras/${id}/open-points`)),
  addOpenPoint: (id: number, description: string) =>
    data<Item>(http.post(`/jiras/${id}/open-points`, { description })),
  resolveOpenPoint: (id: number, pointId: number) => http.post(`/jiras/${id}/open-points/${pointId}/resolve`),
  blockers: (id: number) => data<Item[]>(http.get(`/jiras/${id}/blockers`)),
  addBlocker: (id: number, description: string) =>
    data<Item>(http.post(`/jiras/${id}/blockers`, { description })),
  resolveBlocker: (id: number, blockerId: number) => http.post(`/jiras/${id}/blockers/${blockerId}/resolve`),
  documents: (id: number) => data<DocumentItem[]>(http.get(`/jiras/${id}/documents`)),
  addDocument: (id: number, form: { docType: DocType; name?: string; link?: string; file?: File }) => {
    const body = new FormData()
    body.append('docType', form.docType)
    if (form.name) body.append('name', form.name)
    if (form.link) body.append('link', form.link)
    if (form.file) body.append('file', form.file)
    return data<DocumentItem>(http.post(`/jiras/${id}/documents`, body))
  },
  time: (id: number) => data<TimeEntry[]>(http.get(`/jiras/${id}/time`)),
  logTime: (id: number, body: { hours: number; workDate?: string; note?: string }) =>
    data<TimeEntry>(http.post(`/jiras/${id}/time`, body)),
}

export const dashboardApi = {
  project: (month?: string) => data<ProjectDashboard>(http.get('/dashboard/project', { params: { month } })),
  businessAnalysts: (month?: string) =>
    data<BaStats[]>(http.get('/dashboard/business-analysts', { params: { month } })),
  developers: (month?: string) => data<DeveloperStats[]>(http.get('/dashboard/developers', { params: { month } })),
  testers: (month?: string) => data<TesterStats[]>(http.get('/dashboard/testers', { params: { month } })),
}

export const notificationApi = {
  list: () => data<NotificationItem[]>(http.get('/notifications')),
  unreadCount: () => data<{ count: number }>(http.get('/notifications/unread-count')),
  markRead: (id: number) => http.post(`/notifications/${id}/read`),
  markAllRead: () => http.post('/notifications/read-all'),
}

export const adminApi = {
  audit: (limit = 200) => data<AuditEntry[]>(http.get('/audit', { params: { limit } })),
  runEscalations: () =>
    data<{ openPointEscalations: number; deadlineAlerts: number; missingDocumentAlerts: number }>(
      http.post('/admin/escalations/run'),
    ),
}

export const worklogApi = {
  list: (jiraId: number) => data<WorklogEntry[]>(http.get(`/jiras/${jiraId}/worklogs`)),
  timeline: (jiraId: number) => data<TimelineItem[]>(http.get(`/jiras/${jiraId}/timeline`)),
  add: (jiraId: number, body: WorklogInput) => data<WorklogEntry>(http.post(`/jiras/${jiraId}/worklogs`, body)),
  edit: (id: number, body: WorklogEdit) => data<WorklogEntry>(http.put(`/worklogs/${id}`, body)),
  remove: (id: number) => http.delete(`/worklogs/${id}`),
  recent: (limit = 15) => data<WorklogEntry[]>(http.get('/worklogs/recent', { params: { limit } })),
}

export const importApi = {
  run: (file: File, options: { projectId?: number; month?: string; dryRun: boolean }) => {
    const form = new FormData()
    form.append('file', file)
    form.append('dryRun', String(options.dryRun))
    if (options.projectId) form.append('projectId', String(options.projectId))
    if (options.month) form.append('month', options.month)
    return data<ImportReport>(http.post('/imports/jira', form))
  },
  templatePath: '/imports/jira/template.csv',
}

export const reportApi = {
  daily: (date?: string) => data<DailyReport>(http.get('/reports/daily', { params: { date } })),
  weekly: (date?: string) => data<WeeklyReport>(http.get('/reports/weekly', { params: { date } })),
  monthly: (month?: string) => data<MonthlyReport>(http.get('/reports/monthly', { params: { month } })),
}

/** Downloads through axios so the Authorization header is sent. */
export async function downloadFile(url: string, fallbackName: string) {
  const response = await http.get(url, { responseType: 'blob' })
  const disposition: string | undefined = response.headers['content-disposition']
  const match = disposition?.match(/filename\*?=(?:UTF-8'')?"?([^";]+)"?/i)
  const name = match ? decodeURIComponent(match[1]) : fallbackName
  const href = URL.createObjectURL(response.data)
  const link = document.createElement('a')
  link.href = href
  link.download = name
  link.click()
  URL.revokeObjectURL(href)
}
