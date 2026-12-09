// 3.2.34 (Pete): the Owner's System page and the Championships page (as the app's InfoScreens.kt).
import { useState } from 'preact/hooks'
import { Bar, Card, Loading, useLoad } from './common'
import { championships, systemStatus } from '../data/admin'
import { BOW_STYLES } from '../domain/round'

const when = (s?: string | null) => {
  if (!s) return '–'
  const d = new Date(s.endsWith('Z') ? s : s + 'Z')
  return isNaN(d.getTime()) ? s : d.toLocaleString('en-GB', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' })
}
const Rows = ({ rows }: { rows: [string, string][] }) =>
  <table class="card-table"><tbody>{rows.map(([k, v]) => <tr><td class="sub">{k}</td><td style="text-align:right">{v}</td></tr>)}</tbody></table>

export function SystemPage() {
  const [data, retry] = useLoad(systemStatus)
  return <>
    <Bar title="System" />
    <main><Loading load={data} retry={retry}>{(j: any) => {
      const c = j.counts ?? {}
      const up = j.startedUtc ? Math.max(0, Date.now() - new Date(j.startedUtc.endsWith('Z') ? j.startedUtc : j.startedUtc + 'Z').getTime()) : 0
      const upText = `${Math.floor(up / 864e5)} d ${Math.floor(up / 36e5) % 24} h ${Math.floor(up / 6e4) % 60} min`
      return <>
        <Card title="Versions" cls={j.schemaOk === false ? 'err' : ''}><Rows rows={[
          ['API', j.apiVersion], ['.NET', j.dotnetVersion ?? '–'], ['Server OS', j.os ?? '–'], ['Database schema', `${j.schemaVersion} (needs ${j.requiredSchema})`], ['SQL Server', j.sqlServerVersion ?? '–']]} /></Card>
        <Card title="Server"><Rows rows={[
          ['Database answered in', `${j.databaseMs} ms`], ['Server time', when(j.serverTimeUtc)], ['API started', when(j.startedUtc)], ['Up for', upText], ['Your IP (as the rate limits see it)', j.yourIp ?? '–']]} /></Card>
        <Card title="Counts"><Rows rows={[
          ['Archers', `${c.archers} (${c.activeArchers30d} active in 30 days)`], ['Signed-in devices (30 days)', `${c.signedInDevices}`],
          ['Rounds', `${c.rounds} (${c.finishedRounds} finished)`], ['Rounds changed in 7 days', `${c.roundsLast7d}`],
          ['Locations', `${c.publicLocations} public, ${c.privateLocations} private`], ['Live groups', `${c.liveGroups}`]]} /></Card>
        <Card title="Apps calling since the API started"><Rows rows={(j.apps ?? []).length ? j.apps.map((a: any) => [a.app, when(a.lastSeenUtc)]) : [['None yet', '']]} /></Card>
        <Card title="Weekly jobs"><Rows rows={[
          ['Championship results last checked', when(j.jobs?.resultsCheckedUtc)], ['Handicaps last fitted', when(j.jobs?.handicapFittedUtc)]]} /></Card>
      </>
    }}</Loading></main>
  </>
}

const STYLE_NAME = Object.fromEntries(BOW_STYLES.map(b => [b.code, b.name]))
const CLASS_NAME: Record<string, string> = { G: 'Gents', L: 'Ladies', JB: 'Junior Boys', JG: 'Junior Girls', CB: 'U12 Boys', CG: 'U12 Girls' }
const CLASS_ORDER = Object.keys(CLASS_NAME)
interface Row { champs: string; year: number; style: string; cls: string; entries: number; first: number | null; second: number | null; third: number | null; average: number | null }

function Bars({ items }: { items: [string, number][] }) {
  const max = Math.max(1, ...items.map(i => i[1]))
  return <div class="col" style="gap:4px">{items.map(([k, n]) =>
    <div class="row" style="flex-wrap:nowrap;gap:8px"><span class="sub" style="width:150px;flex:none;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">{k}</span>
      <span style="flex:1;height:8px;border-radius:4px;background:var(--outline-v)"><span style={`display:block;height:8px;border-radius:4px;background:var(--primary);width:${(100 * n) / max}%`} /></span>
      <span class="sub" style="width:40px;flex:none;text-align:right">{n}</span></div>)}</div>
}

function Trend({ points }: { points: { year: number; win: number; avg: number | null }[] }) {
  const vals = points.flatMap(p => p.avg == null ? [p.win] : [p.win, p.avg])
  const lo = Math.min(...vals) - 0.5, hi = Math.max(...vals) + 0.5, W = 600, H = 150
  const x = (i: number) => points.length === 1 ? W / 2 : 10 + (i * (W - 20)) / (points.length - 1)
  const y = (v: number) => 10 + (H - 20) * (1 - (v - lo) / (hi - lo))
  return <svg viewBox={`0 0 ${W} ${H}`} style="width:100%;height:auto" role="img" aria-label="Winning and average points per target by year">
    <polyline fill="none" stroke="var(--primary)" stroke-width="3" points={points.map((p, i) => `${x(i)},${y(p.win)}`).join(' ')} />
    {points.map((p, i) => <><circle cx={x(i)} cy={y(p.win)} r="4" fill="var(--primary)"><title>{`${p.year}: winner ${p.win.toFixed(1)}`}</title></circle>
      {p.avg != null && <circle cx={x(i)} cy={y(p.avg)} r="4" fill="var(--muted)"><title>{`${p.year}: average ${p.avg.toFixed(1)}`}</title></circle>}</>)}
  </svg>
}

/** 3.2.35 (Pete): the Handicaps page's Championships tab (was its own Home tile in 3.2.34). */
export function ChampionshipsTab({ onMultipliers, initialChamps }: { onMultipliers: () => void; initialChamps?: string }) {
  const [data, retry] = useLoad(championships)
  const [champs, setChamps] = useState(initialChamps === '3DS' ? '3DS' : 'NATIONALS')
  const [style, setStyle] = useState('')
  const [cls, setCls] = useState('G')
  return <>
    <h2 style="margin:0">Championships</h2>
    <p>The class multipliers are worked out from these results: a typical archer of each bow style and class at the NFAS Nationals and 3D Championships. Statistics only – no names.</p>
    <button class="outlined" style="align-self:flex-start" onClick={onMultipliers}>See the multipliers</button>
    <Loading load={data} retry={retry}>{(j: any) => {
      const events = (j.events ?? []).filter((e: any) => e.champs === champs)
      const rows: Row[] = (j.classes ?? []).filter((r: Row) => r.champs === champs)
      const byStyle = Object.entries(rows.reduce((m: Record<string, number>, r) => ({ ...m, [r.style]: (m[r.style] ?? 0) + r.entries }), {})).sort((a, b) => b[1] - a[1])
      const styles = byStyle.map(s => s[0])
      const st = styles.includes(style) ? style : styles[0] ?? ''
      const classes = [...new Set(rows.filter(r => r.style === st).map(r => r.cls))].sort((a, b) => CLASS_ORDER.indexOf(a) - CLASS_ORDER.indexOf(b))
      const cl = classes.includes(cls) ? cls : classes[0] ?? ''
      const chosen = rows.filter(r => r.style === st && r.cls === cl).sort((a, b) => b.year - a.year)
      const targets: Record<number, number | null> = Object.fromEntries(events.map((e: any) => [e.year, e.targetsPerDay]))
      const trend = chosen.filter(r => r.first != null && targets[r.year]).sort((a, b) => a.year - b.year)
        .map(r => ({ year: r.year, win: r.first! / (2 * targets[r.year]!), avg: r.average == null ? null : r.average / (2 * targets[r.year]!) }))
      return <>
        <div class="row" style="gap:8px">
          <button class={champs === 'NATIONALS' ? 'tonal' : 'outlined'} onClick={() => setChamps('NATIONALS')}>NFAS Nationals</button>
          <button class={champs === '3DS' ? 'tonal' : 'outlined'} onClick={() => setChamps('3DS')}>NFAS 3D Championships</button>
        </div>
        {!events.length ? <p class="sub">No results yet.</p> : <>
          <Card title="Winning scores" sub={`${STYLE_NAME[st] ?? st} · ${CLASS_NAME[cl] ?? cl}. Totals are over both days.`}>
            <div class="row" style="gap:6px">{styles.map(s => <button class={s === st ? 'tonal' : 'outlined'} onClick={() => setStyle(s)}>{s}</button>)}</div>
            <div class="row" style="gap:6px">{classes.map(k => <button class={k === cl ? 'tonal' : 'outlined'} onClick={() => setCls(k)}>{CLASS_NAME[k] ?? k}</button>)}</div>
            <table class="card-table"><thead><tr><th>Year</th><th>1st</th><th>2nd</th><th>3rd</th><th>Avg</th><th>Archers</th></tr></thead>
              <tbody>{chosen.map(r => <tr><td>{r.year}{targets[r.year] ? <span class="sub"> ({targets[r.year]! * 2})</span> : null}</td>
                <td>{r.first ?? '–'}</td><td>{r.second ?? '–'}</td><td>{r.third ?? '–'}</td><td>{r.average == null ? '–' : Math.round(r.average)}</td><td>{r.entries}</td></tr>)}</tbody></table>
            <div class="sub">(n) = targets over the two days. – = positions only published that year.</div>
          </Card>
          {trend.length >= 2 && <Card title="Over the years (points per target)" sub={`Line: winner · grey dots: average. ${trend[0].year}–${trend[trend.length - 1].year}.`}>
            <Trend points={trend} /></Card>}
          <Card title="Entries each year"><Bars items={events.map((e: any) => [String(e.year), e.entries])} /></Card>
          <Card title="Entries by bow style (all years)"><Bars items={byStyle.map(([s, n]) => [STYLE_NAME[s] ?? s, n])} /></Card>
        </>}
      </>
    }}</Loading>
  </>
}
