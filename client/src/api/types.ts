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
  active: boolean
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
