import { Tab, Tabs } from '@mui/material'
import CalendarMonthOutlined from '@mui/icons-material/CalendarMonthOutlined'
import DateRangeOutlined from '@mui/icons-material/DateRangeOutlined'
import TodayOutlined from '@mui/icons-material/TodayOutlined'
import { useNavigate, useParams } from 'react-router-dom'
import { PageHeader } from '../../components/ui'
import { DailyView } from './DailyView'
import { MonthlyView } from './MonthlyView'
import { WeeklyView } from './WeeklyView'

const VIEWS = ['daily', 'weekly', 'monthly'] as const

export function ReportsPage() {
  const { view } = useParams()
  const navigate = useNavigate()
  const current = VIEWS.find((v) => v === view) ?? 'daily'

  return (
    <>
      <PageHeader
        title="Reports"
        subtitle="Daily activity, weekly movement across statuses and monthly team performance"
      />
      <Tabs
        value={current}
        onChange={(_, value: string) => navigate(`/reports/${value}`)}
        sx={{ mb: 2.5, borderBottom: 1, borderColor: 'divider' }}
        className="no-print"
      >
        <Tab value="daily" label="Daily" icon={<TodayOutlined fontSize="small" />} iconPosition="start" />
        <Tab value="weekly" label="Weekly" icon={<DateRangeOutlined fontSize="small" />} iconPosition="start" />
        <Tab value="monthly" label="Monthly" icon={<CalendarMonthOutlined fontSize="small" />} iconPosition="start" />
      </Tabs>
      {current === 'daily' && <DailyView />}
      {current === 'weekly' && <WeeklyView />}
      {current === 'monthly' && <MonthlyView />}
    </>
  )
}
