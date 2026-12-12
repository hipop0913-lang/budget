import { addDays, Kind } from './model'
import { Recur, Schedule } from './recur'
import type { InboxItem } from './store'

export interface RecurringInboxMatch {
  schedule: Schedule
  due: string
  reason: string
}

const clean = (v: string) => v.toLowerCase().replace(/[^가-힣a-z0-9]/g, '')
const validDate = (v: string) => /^\d{4}-\d{2}-\d{2}$/.test(v) &&
  Number.isFinite(Date.parse(v)) && new Date(v).toISOString().slice(0, 10) === v

export function recurringCandidates(item: InboxItem, schedules: Schedule[], today: string): RecurringInboxMatch[] {
  if (item.kind !== 'expense' || item.amount <= 0 || !item.dateFromText || !validDate(item.date) || item.date > today) return []
  const party = clean(item.party)
  const account = item.account === '미지정' ? '' : item.account
  const from = addDays(item.date, -2), to = addDays(item.date, 2)
  return schedules.flatMap(schedule => {
    if (!schedule.enabled || schedule.kind !== Kind.EXPENSE || schedule.amount !== item.amount || !schedule.category.trim() ||
        !validDate(schedule.startDate) || (account && account !== schedule.account)) return []
    const accountMatched = !!account && account === schedule.account
    const partyMatched = party.length >= 2 && [schedule.counterparty, schedule.name, schedule.note].some(v => clean(v) === party)
    if (!accountMatched && !partyMatched) return []
    const dates = Recur.between(schedule.startDate, schedule.freq, schedule.anchor, from, to)
    const due = dates.includes(item.date) ? item.date : dates.length === 1 ? dates[0] : ''
    if (!due) return []
    const reason = ['금액 일치', ...(accountMatched ? ['결제수단 일치'] : []), ...(partyMatched ? ['거래처 일치'] : [])].join(' · ')
    return [{ schedule, due, reason }]
  })
}

export function recurringEntry(item: InboxItem, match: RecurringInboxMatch) {
  const e = Recur.entryOf(match.schedule, match.due, item.amount)
  return { ...e, date: item.date, time: item.time, counterparty: item.party || e.counterparty }
}
