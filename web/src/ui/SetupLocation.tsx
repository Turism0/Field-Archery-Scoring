import { useEffect, useRef, useState } from 'preact/hooks'
import { Card, Dialog, Field, errorText, go, useData } from './common'
import * as loc from '../data/locations'
import { ApiError } from '../data/api'
import { CATCHMENT_METRES, type PlaceMatch } from '../domain/locationMatch'
import type { PendingPlace } from '../domain/round'

/** 3.2.43 (Pete): the location chosen on the new round screen. */
export type SetupChoice = { id: string; name: string } | { pending: PendingPlace } | null

export interface SetupLocationState {
  finding: boolean
  fix: { lat: number; lon: number } | null
  noFix: boolean
  nearby: loc.NearbyLocation[]
  offline: boolean
  choice: SetupChoice
  /** Filled in from GPS (nearest known location), not chosen by the archer. */
  auto: boolean
  distanceMetres: number | null
}

const empty: SetupLocationState = { finding: false, fix: null, noFix: false, nearby: [], offline: false, choice: null, auto: false, distanceMetres: null }

/** The new round screen's location: looks up where you are once (signed in), and keeps the archer's choice. */
export function useSetupLocation(signedIn: boolean) {
  const [state, setState] = useState<SetupLocationState>(empty)
  const manual = useRef(false)   // the archer chose: GPS doesn't change it

  async function find() {
    setState(s => ({ ...s, finding: true, noFix: false }))
    const fix = await loc.currentPosition(20_000)
    if (!fix) { setState(s => ({ ...s, finding: false, noFix: true, fix: null })); return }
    let nearby: loc.NearbyLocation[] = [], offline = false
    try { const n = await loc.nearbyAt(fix.lat, fix.lon); nearby = n.list; offline = n.cached } catch { offline = true }
    setState(s => {
      const next = { ...s, finding: false, fix, nearby, offline }
      const nearest = nearby[0]
      if (!manual.current && !s.choice && nearest && nearest.distanceMetres <= CATCHMENT_METRES) {
        return { ...next, choice: { id: nearest.id, name: nearest.name }, auto: true, distanceMetres: nearest.distanceMetres }
      }
      return next
    })
  }

  useEffect(() => { if (signedIn) find() }, [signedIn])

  const choose = (c: SetupChoice, distanceMetres: number | null = null) => {
    manual.current = true
    setState(s => ({ ...s, choice: c, auto: false, distanceMetres }))
  }
  return { state, find, choose }
}

export const choiceLabel = (c: SetupChoice) =>
  !c ? null : 'id' in c ? c.name : `${c.pending.name} (new${c.pending.noPin ? ', no map pin' : ''})`

/** The Location card on the new round screen. */
export function SetupLocationCard({ state, signedIn, group, onFind, onChange }: {
  state: SetupLocationState; signedIn: boolean; group: boolean; onFind: () => void; onChange: () => void
}) {
  if (!signedIn) return (
    <Card title="Location">
      <div class="row between"><span class="sub">Sign in to add the shoot location.</span><button onClick={() => go('/account')}>Sign in</button></div>
    </Card>
  )
  const label = choiceLabel(state.choice)
  const sub = label && state.auto ? `Nearest known location${state.distanceMetres != null ? ` (${loc.distanceText(state.distanceMetres)})` : ''}`
    : label || state.finding ? null
    : state.noFix ? "Couldn't get your position. Choose the location, or start without one."
    : state.fix ? 'No known location near you. Choose one or add it.'
    : null
  return (
    <Card title="Location">
      <div class="row between" style="flex-wrap:nowrap">
        <span class="grow"><span>📍 {label ?? (state.finding ? 'Finding where you are…' : 'No location')}</span>
          {sub && <div class="sub">{sub}</div>}
          {state.offline && <div class="sub">No signal: from the locations on this device.</div>}
        </span>
        <button onClick={onChange}>{label ? 'Change' : 'Choose'}</button>
      </div>
      {state.noFix && !state.finding && <button class="outlined" onClick={onFind}>Try my position again</button>}
      <div class="sub">{group ? 'For everyone in the group. ' : ''}You can change it later in Round details.</div>
    </Card>
  )
}

/** Choose the new round's location: nearby, search every known one, add a new one, or none. */
export function ChooseSetupLocation({ open, state, onChoose, onClose }: {
  open: boolean; state: SetupLocationState; onChoose: (c: SetupChoice, distanceMetres?: number | null) => void; onClose: () => void
}) {
  const [known, setKnown] = useState<loc.MapLocation[]>([])
  const [name, setName] = useState('')
  const [priv, setPriv] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [similar, setSimilar] = useState<{ matches: PlaceMatch[]; offline: boolean } | null>(null)
  const champs = useData(loc.getChampionships)

  useEffect(() => {
    if (!open) return
    setName(''); setPriv(false); setError(null); setSimilar(null)
    loc.knownOrCached().then(k => setKnown(k.list), () => setKnown([]))
  }, [open])

  const pendingFor = (skip: string[] = []): PendingPlace => ({
    name: name.trim(), isPrivate: priv, noPin: !state.fix, latitude: state.fix?.lat ?? null, longitude: state.fix?.lon ?? null, skip, matches: [],
  })

  async function add(check: boolean, skip: string[] = []) {
    setBusy(true); setError(null)
    const p = pendingFor(skip)
    try {
      const made = await loc.createPlace(p, check)
      onChoose({ id: made.id, name: made.name }); onClose()
    } catch (e) {
      if (e instanceof loc.NameTaken) { onChoose({ id: e.existing.id, name: e.existing.name }); onClose() }
      else if (e instanceof loc.SimilarExists) setSimilar({ matches: e.matches, offline: false })
      else if (e instanceof ApiError && e.isNetwork) {
        const local = check ? await loc.localMatches(p) : []
        if (local.length) setSimilar({ matches: local, offline: true })
        else { onChoose({ pending: p }); onClose() }   // made when there's signal
      } else setError(errorText(e))
    } finally { setBusy(false) }
  }

  const pick = (id: string, n: string, d: number | null = null) => { onChoose({ id, name: n }, d); onClose() }
  return (
    <Dialog open={open} title="Shoot location" onClose={onClose} actions={<button onClick={onClose}>Close</button>}>
      <div class="col">
        {state.nearby.length > 0 && <>
          <h3 class="section">Near you</h3>
          {state.nearby.slice(0, 8).map(n => <button class="row between plain" disabled={busy} onClick={() => pick(n.id, n.name, n.distanceMetres)}>
            <span>📍 {n.name}</span><span class="sub">{loc.distanceText(n.distanceMetres)}</span></button>)}
        </>}
        <LocationCombo known={known} champs={champs} disabled={busy} onPick={k => pick(k.id, k.name)} />
        <h3 class="section">Not listed? Add it</h3>
        <div class="sub">{state.fix ? "It's pinned on the map where you are now." : 'No position, so it\'s added by name only (no map pin).'}</div>
        <Field label="Club or ground name"><input maxLength={60} value={name} disabled={busy} onInput={e => { setName((e.target as HTMLInputElement).value); setSimilar(null) }} /></Field>
        <label class="row between"><span>Private<div class="sub">Other archers can't see it, e.g. your garden.</div></span>
          <input type="checkbox" style="width:auto" checked={priv} onChange={e => setPriv((e.target as HTMLInputElement).checked)} /></label>
        {similar ? <div class="banner col" style="align-items:stretch">
          <b>Is "{name.trim()}" one of these? They're already known.</b>
          {similar.matches.map(m => <button class="outlined" disabled={busy} onClick={() => pick(m.id, m.name, m.distanceMetres)}>
            {m.name}{m.distanceMetres != null ? ` (${loc.distanceText(m.distanceMetres)})` : ''}</button>)}
          <button class="outlined" disabled={busy} onClick={() => add(false, similar.matches.map(m => m.id))}>
            {similar.offline ? "It's a new place (added when there's signal)" : "No, it's a new place"}</button>
        </div>
        : <button class="filled" disabled={busy || name.trim().length < 2} onClick={() => add(true)}>Add new location</button>}
        {error && <div class="error">{error}</div>}
        <button class="plain" onClick={() => { onChoose(null); onClose() }}>No location for now</button>
      </div>
    </Dialog>
  )
}

/**
 * 3.2.44 (Pete): type to search or open the list – every known location, the championships first (Nationals, then
 * the 3Ds), the rest A to Z. Typing narrows the list.
 */
function LocationCombo({ known, champs, disabled, onPick }: {
  known: loc.MapLocation[]; champs: loc.Championships | undefined; disabled: boolean; onPick: (k: loc.MapLocation) => void
}) {
  const [text, setText] = useState('')
  const [open, setOpen] = useState(false)
  const rank = (id: string) => ({ NATIONALS: 0, '3DS': 1 } as Record<string, number>)[champs?.locations[id] ?? ''] ?? 2
  const ordered = [...known].sort((a, b) => rank(a.id) - rank(b.id) || a.name.localeCompare(b.name, 'en-GB', { sensitivity: 'base' }))
  const term = text.trim().toLowerCase()
  const shown = term ? ordered.filter(k => k.name.toLowerCase().includes(term)) : ordered
  return (
    <div class="combo">
      <label class="field">Search or pick a location
        <div class="row" style="flex-wrap:nowrap;gap:4px">
          <input maxLength={60} value={text} disabled={disabled} placeholder="Type a name, or open the list"
            onFocus={() => setOpen(true)} onInput={e => { setText((e.target as HTMLInputElement).value); setOpen(true) }}
            onKeyDown={e => { if (e.key === 'Escape') setOpen(false) }} />
          <button type="button" class="icon" aria-label={open ? 'Close the list' : 'Open the list'} disabled={disabled} onClick={() => setOpen(o => !o)}>{open ? '▴' : '▾'}</button>
        </div>
      </label>
      {open && <div class="combolist" role="listbox">
        {!shown.length && <div class="sub">No known location matches "{text.trim()}".</div>}
        {shown.map(k => {
          const extra = champs?.locations[k.id] ? "Championship: the year comes from the round's date" : k.isPrivate ? 'Private' : k.latitude == null ? 'No map pin' : null
          return <button type="button" role="option" class="row between plain" disabled={disabled} onClick={() => { setOpen(false); setText(''); onPick(k) }}>
            <span>📍 {k.name}</span>{extra && <span class="sub">{extra}</span>}</button>
        })}
      </div>}
    </div>
  )
}
