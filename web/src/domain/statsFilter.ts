// The Stats screen's filters (3.2, Pete): round types, bow styles and a date range, the same as the app's
// domain/StatsFilter.kt. Pure functions, tested in test/statsFilter.test.ts.
// 3.2.40 (Pete): the dates are Score history's choice – all time, the last 12 months, a year or chosen dates.
import { BOW_STYLES, type Round } from './round'
import type { RoundType } from './scoring'
import { inPeriod, type Period } from './stats'

export interface StatsFilter {
  types: RoundType[]; bows: string[]; period: Period
  /** 3.2.24: only rounds shot with this bow / these arrows; null = any. */
  bowId?: string | null; arrowId?: string | null
}

/** 3.2.40: all time, as Score history starts. */
export const DEFAULT_PERIOD: Period = { kind: 'all' }
const TYPE_ORDER: RoundType[] = ['BIG_GAME', 'WOODSMAN']
const bowIndex = (b: string) => { const i = BOW_STYLES.findIndex(x => x.code === b); return i < 0 ? 99 : i }

/** A saved period, if it still makes sense; before 3.2.40 the default (last year rolling) becomes the last 12 months. */
export function savedPeriod(p: unknown): Period | null {
  const x = p as { kind?: string; years?: number; year?: number; from?: string; to?: string } | null | undefined
  switch (x?.kind) {
    case 'all': return { kind: 'all' }
    case '12m': return { kind: '12m' }
    case 'year': return typeof x.year === 'number' ? { kind: 'year', year: x.year } : null
    case 'between': return x.from || x.to ? { kind: 'between', ...(x.from ? { from: x.from } : {}), ...(x.to ? { to: x.to } : {}) } : null
    case 'ROLLING': return x.years === 1 ? { kind: '12m' } : null
    default: return null
  }
}

export const matchesFilter = (f: StatsFilter, r: Round, today: string) =>
  f.types.includes(r.type) && f.bows.includes(r.bowStyle) && inPeriod(f.period, r.shootDate, today) &&
  (!f.bowId || r.bowId === f.bowId) && (!f.arrowId || r.arrowId === f.arrowId)

/** Round types and bow styles you have finished rounds with (the only ones offered). */
export function availableTypes(rounds: Round[]): RoundType[] {
  return TYPE_ORDER.filter(t => rounds.some(r => r.type === t))
}
export function availableBows(rounds: Round[]): string[] {
  return [...new Set(rounds.map(r => r.bowStyle))].sort((a, b) => bowIndex(a) - bowIndex(b))
}

/**
 * The filter to use: what was chosen last time ([saved]), less anything you no longer have rounds for. The first time
 * (or when nothing saved is left): every round type, your profile's bow style if you've shot with it (else the one
 * you've shot most), and all time.
 */
export function resolveFilter(saved: Partial<StatsFilter> | null, rounds: Round[], profileBow: string | null | undefined): StatsFilter {
  const types = availableTypes(rounds), bows = availableBows(rounds)
  const keptTypes = (saved?.types ?? []).filter(t => types.includes(t))
  const keptBows = (saved?.bows ?? []).filter(b => bows.includes(b))
  let defaultBow: string | undefined = profileBow && bows.includes(profileBow) ? profileBow : undefined
  if (!defaultBow) {
    const count = new Map<string, number>()
    for (const r of rounds) count.set(r.bowStyle, (count.get(r.bowStyle) ?? 0) + 1)
    defaultBow = [...count.entries()].sort((a, b) => b[1] - a[1] || bowIndex(a[0]) - bowIndex(b[0]))[0]?.[0]
  }
  const period = savedPeriod(saved?.period) ?? DEFAULT_PERIOD
  return {
    types: keptTypes.length ? keptTypes : types,
    bows: keptBows.length ? keptBows : defaultBow ? [defaultBow] : [],
    period,
    // 3.2.24: a bow or arrows only while you still have rounds with them.
    ...(saved?.bowId && rounds.some(r => r.bowId === saved.bowId) ? { bowId: saved.bowId } : {}),
    ...(saved?.arrowId && rounds.some(r => r.arrowId === saved.arrowId) ? { arrowId: saved.arrowId } : {}),
  }
}

/** Toggles one value in a multiple choice, never leaving it empty. */
export function toggled<T>(list: T[], value: T, order: (x: T) => number): T[] {
  if (list.includes(value)) return list.length > 1 ? list.filter(x => x !== value) : list
  return [...list, value].sort((a, b) => order(a) - order(b))
}
export const typeOrder = (t: RoundType) => TYPE_ORDER.indexOf(t)
export { bowIndex as bowOrderOf }
