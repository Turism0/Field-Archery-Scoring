// 3.2.40 (Pete): one date choice for Score history and Stats – all time, the last 12 months, a year you have rounds
// in, or chosen dates (as the app's WhenFilterChip).
import { useState } from 'preact/hooks'
import { Dialog, Field, ukDate } from './common'
import { years, type Period } from '../domain/stats'

const fmt = (p: { from?: string; to?: string }) =>
  p.from && p.to ? `${ukDate(p.from)} – ${ukDate(p.to)}` : p.from ? `From ${ukDate(p.from)}` : p.to ? `To ${ukDate(p.to)}` : 'Dates…'

export function WhenSelect({ period, shootDates, onChange }: { period: Period; shootDates: string[]; onChange: (p: Period) => void }) {
  const [dates, setDates] = useState<{ from?: string; to?: string } | null>(null)
  const value = period.kind === 'all' ? '' : period.kind === 'year' ? `y${period.year}` : period.kind === '12m' ? '12m' : 'dates'
  return <>
    <select aria-label="When" class={period.kind !== 'all' ? 'on' : ''} value={value} onChange={e => {
      const v = (e.target as HTMLSelectElement).value
      if (v === 'dates') { setDates(period.kind === 'between' ? period : {}); (e.target as HTMLSelectElement).value = value }
      else onChange(v === '' ? { kind: 'all' } : v === '12m' ? { kind: '12m' } : { kind: 'year', year: Number(v.slice(1)) })
    }}>
      <option value="">When: All time</option><option value="12m">Last 12 months</option>
      {years(shootDates).map(y => <option value={`y${y}`}>{y}</option>)}
      <option value="dates">{period.kind === 'between' ? fmt(period) : 'Choose dates…'}</option>
    </select>
    <Dialog open={!!dates} title="Rounds between" onClose={() => setDates(null)}
      actions={<><button onClick={() => setDates(null)}>Cancel</button>
        <button onClick={() => { onChange(dates?.from || dates?.to ? { kind: 'between', ...dates } : { kind: 'all' }); setDates(null) }}>Show</button></>}>
      <Field label="From (optional)"><input type="date" value={dates?.from ?? ''} onInput={e => setDates({ ...dates, from: (e.target as HTMLInputElement).value || undefined })} /></Field>
      <Field label="To (optional)"><input type="date" value={dates?.to ?? ''} onInput={e => setDates({ ...dates, to: (e.target as HTMLInputElement).value || undefined })} /></Field>
    </Dialog>
  </>
}
