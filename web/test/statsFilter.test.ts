// The Stats screen's filters (3.2): round types, bow styles and a date range. The same cases as StatsFilterTest.kt.
import { describe, expect, it } from 'vitest'
import { newRound, type Round } from '../src/domain/round'
import { matchesFilter, resolveFilter, savedPeriod, toggled, typeOrder } from '../src/domain/statsFilter'
import { inPeriod, type Period } from '../src/domain/stats'
import type { RoundType } from '../src/domain/scoring'

const r = (id: string, date: string, bow: string, type: RoundType = 'BIG_GAME'): Round =>
  ({ ...newRound({ id, shootDate: date, targetCount: 36, archerClass: 'GENTS', ageGroup: 'ADULT', bowStyle: bow, type }), status: 'COMPLETED' })
const TODAY = '2026-11-12'

describe('stats filter', () => {
  it('periods are Score history\'s and survive saving', () => {
    // 3.2.40 (Pete): the same date choice as Score history.
    expect(inPeriod({ kind: '12m' }, '2025-11-13', TODAY)).toBe(true)
    expect(inPeriod({ kind: '12m' }, '2025-11-12', TODAY)).toBe(false)
    const ps: Period[] = [{ kind: 'all' }, { kind: '12m' }, { kind: 'year', year: 2024 }, { kind: 'between', from: '2025-04-01' },
      { kind: 'between', to: '2025-05-01' }, { kind: 'between', from: '2025-04-01', to: '2025-05-01' }]
    for (const p of ps) expect(savedPeriod(JSON.parse(JSON.stringify(p)))).toEqual(p)
    // Saved before 3.2.40: the old default (last year rolling) becomes the last 12 months; the rest start again.
    expect(savedPeriod({ kind: 'ROLLING', years: 1 })).toEqual({ kind: '12m' })
    expect(savedPeriod({ kind: 'CALENDAR', years: 3 })).toBeNull()
    expect(resolveFilter({ period: { kind: 'CALENDAR', years: 5 } } as never, [r('a', '2026-01-01', 'CL')], 'CL').period).toEqual({ kind: 'all' })
  })
  it('first time: every type, the profile bow, all time', () => {
    const rounds = [r('a', '2026-01-01', 'CL'), r('b', '2026-02-01', 'CL'), r('c', '2015-04-12', 'AFB'), r('w', '2026-03-01', 'LB', 'WOODSMAN')]
    expect(resolveFilter(null, rounds, 'AFB')).toEqual({ types: ['BIG_GAME', 'WOODSMAN'], bows: ['AFB'], period: { kind: 'all' } })
    // A profile bow with no rounds (or none set): the bow shot most.
    expect(resolveFilter(null, rounds, 'BB').bows).toEqual(['CL'])
    expect(resolveFilter(null, rounds, null).bows).toEqual(['CL'])
  })
  it('remembers the last choice, less anything with no rounds', () => {
    const rounds = [r('a', '2026-01-01', 'CL'), r('c', '2015-04-12', 'AFB')]
    const saved = { types: ['WOODSMAN', 'BIG_GAME'] as RoundType[], bows: ['AFB', 'LB'], period: { kind: 'year' as const, year: 2015 } }
    expect(resolveFilter(saved, rounds, 'CL')).toEqual({ types: ['BIG_GAME'], bows: ['AFB'], period: { kind: 'year', year: 2015 } })
    // Nothing left of a saved choice: back to the defaults for that part.
    expect(resolveFilter({ bows: ['LB'] }, rounds, 'CL').bows).toEqual(['CL'])
  })
  it('matches type, bow and dates', () => {
    const f = { types: ['BIG_GAME'] as RoundType[], bows: ['CL', 'AFB'], period: { kind: '12m' as const } }
    expect(matchesFilter(f, r('a', '2026-06-01', 'CL'), TODAY)).toBe(true)
    expect(matchesFilter(f, r('b', '2026-06-01', 'LB'), TODAY)).toBe(false)
    expect(matchesFilter(f, r('c', '2024-06-01', 'CL'), TODAY)).toBe(false)
    expect(matchesFilter(f, r('w', '2026-06-01', 'CL', 'WOODSMAN'), TODAY)).toBe(false)
  })
  it('toggling never leaves a choice empty', () => {
    expect(toggled<RoundType>(['BIG_GAME'], 'BIG_GAME', typeOrder)).toEqual(['BIG_GAME'])
    expect(toggled<RoundType>(['WOODSMAN'], 'BIG_GAME', typeOrder)).toEqual(['BIG_GAME', 'WOODSMAN'])
    expect(toggled<RoundType>(['BIG_GAME', 'WOODSMAN'], 'BIG_GAME', typeOrder)).toEqual(['WOODSMAN'])
  })
})
