export type Role = 'ADMIN' | 'BUSINESS_ANALYST' | 'DEVELOPER' | 'TESTER' | 'VIEWER'

export type Phase =
  | 'DESIGN'
  | 'DEVELOPMENT'
  | 'TESTING'
  | 'UAT'
  | 'READY_FOR_DEPLOYMENT'
  | 'DEPLOYED'
  | 'CLOSED'

export type JiraType = 'FEATURE' | 'ENHANCEMENT' | 'BUG_FIX' | 'PRODUCTION_ISSUE' | 'TASK'
export type Priority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL'
export type Complexity = 'LOW' | 'MEDIUM' | 'HIGH'
export type WorkStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'ON_HOLD' | 'COMPLETED'
export type CodeReviewStatus = 'PENDING' | 'IN_REVIEW' | 'APPROVED' | 'REJECTED'
export type TestStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'PASSED' | 'FAILED'
export type DocType = 'TTD' | 'WBS' | 'FSD' | 'DEPLOYMENT' | 'LESSONS_LEARNED' | 'OTHER'

export const PHASES: Phase[] = [
  'DESIGN',
  'DEVELOPMENT',
  'TESTING',
  'UAT',
  'READY_FOR_DEPLOYMENT',
  'DEPLOYED',
  'CLOSED',
]
export const JIRA_TYPES: JiraType[] = ['FEATURE', 'ENHANCEMENT', 'BUG_FIX', 'PRODUCTION_ISSUE', 'TASK']
export const PRIORITIES: Priority[] = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']
export const COMPLEXITIES: Complexity[] = ['LOW', 'MEDIUM', 'HIGH']
export const WORK_STATUSES: WorkStatus[] = ['NOT_STARTED', 'IN_PROGRESS', 'ON_HOLD', 'COMPLETED']
export const CODE_REVIEW_STATUSES: CodeReviewStatus[] = ['PENDING', 'IN_REVIEW', 'APPROVED', 'REJECTED']
export const TEST_STATUSES: TestStatus[] = ['NOT_STARTED', 'IN_PROGRESS', 'PASSED', 'FAILED']
export const DOC_TYPES: DocType[] = ['TTD', 'WBS', 'FSD', 'DEPLOYMENT', 'LESSONS_LEARNED', 'OTHER']
export const ROLES: Role[] = ['ADMIN', 'BUSINESS_ANALYST', 'DEVELOPER', 'TESTER', 'VIEWER']

export interface User {
  id: number
  name: string
  email: string
  role: Role
  status: UserStatus
  createdAt: string
}

export interface Ref {
  id: number
  name: string
}

export interface Project {
  id: number
  name: string
  description?: string
}

export interface Jira {
  id: number
  jiraKey: string
  title: string
  description?: string
  type: JiraType
  priority: Priority
  sprint?: string
  releaseName?: string
  clientName?: string
  businessInfo?: string
  estimationHours?: number
  complexity?: Complexity
  storyPoints?: number
  phase: Phase
  month: string
  createdMonth: string
  carryForwardCount: number
  project: Ref
  assignedBa?: Ref
  assignedDeveloper?: Ref
  assignedTester?: Ref
  dueDate?: string
  createdAt: string
  completedAt?: string
  overdue: boolean
  openPoints: number
  openBlockers: number
  designStatus: WorkStatus
  fsdLink?: string
  designChangesCount: number
  designPlannedDate?: string
  designActualDate?: string
  devStatus: WorkStatus
  codeReviewStatus: CodeReviewStatus
  codeReviewRejections: number
  reopenCount: number
  devPlannedDate?: string
  devActualDate?: string
  technicalNotes?: string
  loggedHours: number
  testCaseStatus: TestStatus
  testCompletionPercent: number
  defectCount: number
  uatDefects: number
  prodDefects: number
  testPlannedDate?: string
  testActualDate?: string
  testExecutionHours: number
  progressPercent: number
  businessValidationStatus: ValidationStatus
  latestUpdate?: LatestUpdate
}

export interface JiraDetailsInput {
  jiraKey: string
  title: string
  description?: string
  type?: JiraType
  priority?: Priority
  sprint?: string
  releaseName?: string
  clientName?: string
  businessInfo?: string
  estimationHours?: number
  complexity?: Complexity
  storyPoints?: number
  projectId: number
  month?: string
  dueDate?: string
  assignedBaId?: number
  assignedDeveloperId?: number
  assignedTesterId?: number
}

export interface Item {
  id: number
  description: string
  status: 'OPEN' | 'RESOLVED'
  raisedBy?: string
  createdAt: string
  resolvedBy?: string
  resolvedAt?: string
  ageDays: number
}

export interface DocumentItem {
  id: number
  docType: DocType
  name: string
  externalUrl?: string
  uploadedFile: boolean
  sizeBytes?: number
  uploadedBy?: string
  uploadedAt: string
}

export interface AuditEntry {
  id: number
  jiraId?: number
  jiraKey?: string
  action: string
  field?: string
  oldValue?: string
  newValue?: string
  userName?: string
  createdAt: string
}

export interface NotificationItem {
  id: number
  jiraKey?: string
  type: string
  message: string
  read: boolean
  createdAt: string
}

export interface TimeEntry {
  id: number
  userName: string
  hours: number
  workDate: string
  note?: string
}

export interface MonthTrend {
  month: string
  created: number
  closed: number
  delayed: number
}

export interface ProjectDashboard {
  total: number
  completed: number
  inProgress: number
  blocked: number
  overdue: number
  phaseDistribution: Record<string, number>
  monthlyTrend: MonthTrend[]
}

export interface BaStats {
  userId: number
  name: string
  assigned: number
  completed: number
  avgDesignDays: number
  openPointsPerJira: number
  fsdRevisions: number
  delayedDesigns: number
  efficiency: number
}

export interface DeveloperStats {
  userId: number
  name: string
  assigned: number
  completed: number
  avgDevelopmentDays: number
  reopened: number
  codeReviewRejections: number
  blocked: number
  assignedStoryPoints: number
  completedStoryPoints: number
  loggedHours: number
  performance: number
}

export interface TesterStats {
  userId: number
  name: string
  assigned: number
  tested: number
  defects: number
  uatDefects: number
  productionDefects: number
  testCoverage: number
  executionHours: number
}

export interface CarryForwardResult {
  fromMonth: string
  toMonth: string
  carriedForward: number
}

export interface JiraFilters {
  month?: string
  phase?: Phase
  projectId?: number
  q?: string
  mine?: boolean
}

// ---------- users and sign-up ----------

export type UserStatus = 'PENDING' | 'ACTIVE' | 'INACTIVE'

export interface RegistrationResult {
  status: UserStatus
  message: string
}

export interface UserCounts {
  pending: number
  active: number
  inactive: number
}

// ---------- worklog and timeline ----------

export type ValidationStatus = 'NOT_STARTED' | 'IN_PROGRESS' | 'VALIDATED' | 'REJECTED'
export const VALIDATION_STATUSES: ValidationStatus[] = ['NOT_STARTED', 'IN_PROGRESS', 'VALIDATED', 'REJECTED']

export interface LatestUpdate {
  id: number
  date: string
  author: string
  role: Role
  completed?: string
  statusNote?: string
  nextSteps?: string
  blockers?: string
  comments?: string
  progressPercent?: number
}

export interface WorklogEntry {
  id: number
  jiraId: number
  jiraKey: string
  jiraTitle: string
  entryDate: string
  authorId: number
  author: string
  authorRole: Role
  completedToday?: string
  progressPercent?: number
  statusNote?: string
  nextSteps?: string
  blockers?: string
  testingActivities?: string
  testingStatus?: TestStatus
  validationStatus?: ValidationStatus
  comments?: string
  createdAt: string
  edited: boolean
  /** History brought in from an Excel or CSV tracker; its time of day is the import time, so it is not shown. */
  imported: boolean
}

export interface WorklogInput {
  entryDate?: string
  completedToday?: string
  progressPercent?: number
  statusNote?: string
  nextSteps?: string
  blockers?: string
  raiseBlocker?: boolean
  testingActivities?: string
  testingStatus?: TestStatus
  validationStatus?: ValidationStatus
  comments?: string
}

export interface WorklogEdit {
  completedToday?: string
  statusNote?: string
  nextSteps?: string
  blockers?: string
  testingActivities?: string
  comments?: string
}

export interface TimelineItem {
  kind: 'UPDATE' | 'STATUS_CHANGE' | 'EVENT'
  date: string
  at: string
  user?: string
  role?: Role
  update?: WorklogEntry
  fromValue?: string
  toValue?: string
  action?: string
  text?: string
}

// ---------- import ----------

export interface ImportRow {
  /** Set when the workbook has several sheets. */
  sheet?: string | null
  row: number
  jiraKey?: string
  action: 'CREATE' | 'UPDATE' | 'UNCHANGED' | 'ERROR'
  changes: number
  errors: string[]
  warnings: string[]
  /** What the importer worked out for the row: phase, progress, due date, timeline entries. */
  notes: string[]
}

export interface ImportReport {
  fileName: string
  dryRun: boolean
  totalRows: number
  created: number
  updated: number
  unchanged: number
  failed: number
  warnings: number
  /** Repeated header rows and section titles skipped between tables. */
  ignoredRows: number
  ignoredColumns: string[]
  fileErrors: string[]
  notes: string[]
  rows: ImportRow[]
}

// ---------- reports ----------

export interface Movement {
  jiraId: number
  jiraKey: string
  title?: string
  from: string
  to: string
  by?: string
  at: string
}

export interface DailyReport {
  date: string
  summary: {
    updates: number
    jiraUpdated: number
    contributors: number
    completedItems: number
    openJira: number
    blockedJira: number
    jiraWithoutUpdate: number
  }
  completed: {
    jiraId: number
    jiraKey: string
    title: string
    author: string
    role: Role
    text: string
    progressPercent?: number
  }[]
  blockers: {
    source: 'TRACKED' | 'REPORTED'
    jiraId: number
    jiraKey: string
    title: string
    text: string
    reportedBy?: string
    ageDays: number
  }[]
  openTasks: {
    jiraId: number
    jiraKey: string
    title: string
    phase: Phase
    priority: Priority
    progressPercent: number
    owner?: string
    dueDate?: string
    overdue: boolean
    updatedOnDate: boolean
    nextSteps?: string
    lastUpdate?: string
  }[]
  movements: Movement[]
}

export interface WeeklyReport {
  weekStart: string
  weekEnd: string
  summary: {
    updates: number
    jiraWithActivity: number
    created: number
    completed: number
    pendingAtEnd: number
    movedForward: number
    movedBackward: number
    blockedNow: number
  }
  phaseAtStart: Record<string, number>
  phaseAtEnd: Record<string, number>
  movementMatrix: { from: string; to: string; count: number }[]
  movements: Movement[]
  days: { date: string; updates: number; completedItems: number; movements: number }[]
  jiras: {
    jiraId: number
    jiraKey: string
    title: string
    phaseAtStart?: string
    phaseAtEnd?: string
    progressStart?: number
    progressEnd?: number
    updates: number
    openBlockers: number
    lastUpdate?: string
  }[]
}

export interface MonthlyReport {
  month: string
  summary: {
    created: number
    closed: number
    carriedIn: number
    openAtEnd: number
    closureRate: number
    avgCycleDays: number
    updates: number
    activeContributors: number
  }
  closedByType: Record<string, number>
  weeks: { weekStart: string; created: number; closed: number; updates: number }[]
  trend: { month: string; created: number; closed: number; openAtEnd: number; avgCycleDays: number; updates: number }[]
  team: {
    userId: number
    name: string
    role: Role
    assigned: number
    completed: number
    completionRate: number
    updates: number
    activeDays: number
    blocked: number
    overdue: number
  }[]
}
