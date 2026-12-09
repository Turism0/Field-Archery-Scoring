import { useEffect, useMemo, useState } from 'preact/hooks'
import { EquipmentPickers, equipmentChoice, useKit } from './Equipment'
import { useEquipmentInGroup } from '../data/rounds'
import qrcode from 'qrcode-generator'
import { Bar, Card, Dialog, NameArcherDialog, Seg, Select, errorText, go, replace, today, toast, useData } from './common'
import { getArcherNames, setArcherName } from '../data/archerNames'
import { displayName, usernameUnder } from '../domain/archerNames'
import { QrScanner } from './QrScanner'
import { getAccount, getProfile } from '../data/account'
import { groupRounds } from '../data/db'
import { deleteRound } from '../data/rounds'
import * as live from '../data/live'
import { AGE_NAMES, BOW_STYLES, CLASS_NAMES, ageGroupFor, type AgeGroup, type ArcherClass } from '../domain/round'

/** Join a live group with its code: scan the host's QR (2.7.06) or type the code. */
export function Join({ code: startCode }: { code: string }) {
  const account = useData(getAccount)
  const [code, setCode] = useState(live.cleanCode(startCode))
  const [cls, setCls] = useState<ArcherClass>()
  const [age, setAge] = useState<AgeGroup>()
  const [bow, setBow] = useState<string>()
  const [bowId, setBowId] = useState<string | null>(null)       // 3.2.24
  const [arrowId, setArrowId] = useState<string | null>(null)
  const kit = useKit()
  const choice = equipmentChoice(kit, bow, bowId, arrowId)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [scanning, setScanning] = useState(false)
  useEffect(() => {
    getProfile().then(p => {
      setCls(p.archerClass); setBow(p.bowStyle)
      setAge(p.ageGroupManual ?? (p.dateOfBirth ? ageGroupFor(p.dateOfBirth, today()) ?? undefined : undefined))
    })
  }, [])
  const valid = code.length === 6 && cls && age && bow && !!account

  async function join() {
    setBusy(true); setError(null)
    try {
      const gid = await live.join(code, cls!, age!, bow!)
      await useEquipmentInGroup(gid, choice?.bowId ?? null, choice?.arrowId ?? null)   // 3.2.24
      replace(`/lobby/${gid}`)
    } catch (e) { setError(errorText(e)) } finally { setBusy(false) }
  }

  return (
    <>
      <Bar title="Join a live group" help="join" />
      <main class="form">
        {!account && <div class="card err row between"><span>Sign in to join a live group.</span><button onClick={() => go('/account')}>Sign in</button></div>}
        <Card title="Group code" sub="Scan the QR on the host's phone, or type the 6-character code. You need to be signed in, and the web app needs signal for live groups.">
          <button class="tonal" style="align-self:flex-start" onClick={() => setScanning(true)}>Scan QR code</button>
          <input class="code" autocapitalize="characters" autocomplete="off" value={code} onInput={e => setCode(live.cleanCode((e.target as HTMLInputElement).value))} />
        </Card>
        <QrScanner open={scanning} onClose={() => setScanning(false)} hint="Point the camera at the QR on the host's phone (in the group's lobby)."
          onResult={text => {
            setScanning(false)
            if (!live.isJoinQr(text)) { toast("That QR isn't a Field Archery Scoring group code."); return }
            setCode(live.cleanCode(text)); toast('Code scanned.')
          }} />
        <Card title="You" sub="Filled in from your profile. Changes here only affect this round.">
          <Seg<ArcherClass> options={['GENTS', 'LADIES']} value={cls} label={c => CLASS_NAMES[c]} onChange={setCls} />
          <Select<AgeGroup> label="Age group" value={age} options={['ADULT', 'JUNIOR', 'CUB']} optionLabel={a => AGE_NAMES[a]} onChange={setAge} />
          <Select label="Bow style" value={bow} options={BOW_STYLES.map(b => b.code)} optionLabel={c => `${BOW_STYLES.find(b => b.code === c)!.name} (${c})`} onChange={setBow} />
          {/* 3.2.24 (Pete): your bow and arrows (only asked with two or more). */}
          <EquipmentPickers choice={choice} onBow={id => { setBowId(id); setArrowId(null) }} onArrows={setArrowId} />
        </Card>
        {error && <div class="card err">{error}</div>}
        <button class="filled wide" disabled={!valid || busy} onClick={join}>{busy ? 'Joining…' : 'Join'}</button>
      </main>
    </>
  )
}

/** Before scoring starts: the code and QR, who's in, and (host) Start. Every phone opens scoring once the host starts. */
/**
 * 3.2.50 / 3.2.51 (Pete): the host's phone hasn't been in touch: every phone in the group is asked (web phones too,
 * after a signal check); the first to take over becomes the host. Shared with scoring.
 */
export function HostGoneDialog({ s, names, onTakeOver }: { s: live.LiveState; names: Record<string, string>; onTakeOver: () => void }) {
  const hostId = live.hostMemberId(s)
  const [answered, setAnswered] = useState<string | null>(null)
  const open = !!s.hostQuiet && live.canTakeOver(s) && !!hostId && answered !== hostId
  const host = s.members.find(m => m.memberId === hostId)
  return (
    <Dialog open={open} title="The host's phone has gone quiet" onClose={() => setAnswered(hostId ?? null)}
      actions={<><button onClick={() => setAnswered(hostId ?? null)}>Not now</button>
        <button onClick={() => { setAnswered(hostId ?? null); onTakeOver() }}>Take over</button></>}>
      {host ? displayName(host.name, host.archerId, names) : 'The host'}'s phone hasn't been in touch for a while. If it's stopped working, take over as host so the group can carry on: the first phone to take over becomes the host. The host can join again with the code on any phone to get their card back. On the web app, only where there's good signal.
    </Dialog>
  )
}

export function Lobby({ groupId }: { groupId: string }) {
  const info = useData(() => live.liveInfo(groupId), [groupId])
  const [s, setS] = useState<live.LiveState | null>(null)
  const [problem, setProblem] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [ask, setAsk] = useState<'cancel' | 'early' | 'takeover' | null>(null)
  const names = useData(getArcherNames) ?? {}   // 3.2.23
  const [naming, setNaming] = useState<live.LiveMember | null>(null)

  useEffect(() => {
    let alive = true
    const tick = async () => {
      try { const st = await live.refresh(groupId); if (alive) { setS(st); setProblem(null) } }
      catch (e) { if (alive) setProblem(errorText(e)) }
    }
    tick()
    const t = setInterval(tick, 3000)
    return () => { alive = false; clearInterval(t) }
  }, [groupId])

  // 3.2.51 (Pete): hosting from the web app: screen on where allowed, and tell the server when it goes to sleep.
  const hosting = !!s && live.isHost(s) && s.status !== 'CLOSED'
  useEffect(() => hosting ? live.keepHostAwake(groupId) : undefined, [groupId, hosting])

  // Started (or finished while away): straight to scoring.
  useEffect(() => {
    if (s && (s.status === 'STARTED' || s.status === 'CLOSED')) groupRounds(groupId).then(rs => {
      const mine = rs.find(r => r.id === s.myMemberId)
      if (mine) replace(`/score/${rs.sort((a, b) => (a.groupOrder ?? 0) - (b.groupOrder ?? 0))[0].id}`)
      else if (s.status === 'CLOSED') replace('/')
    })
  }, [s?.status])

  const qr = useMemo(() => {
    if (!s) return ''
    const q = qrcode(0, 'M'); q.addData(live.qrText(s.code)); q.make()
    return q.createSvgTag({ cellSize: 6, margin: 2, scalable: true })
  }, [s?.code])

  async function act(f: () => Promise<void>) {
    setBusy(true)
    try { await f() } catch (e) { setProblem(errorText(e)) } finally { setBusy(false) }
  }

  if (!s) return <><Bar title="Live group" onBack={() => go('/')} /><main><p>{problem ? `Can't reach the server: ${problem}` : 'Connecting…'}</p></main></>
  const host = live.isHost(s)
  const expected = info?.expected ?? 0
  const everyoneIn = s.members.length >= expected

  return (
    <>
      <Bar title="Live group" onBack={() => go('/')} help="lobby" />
      <main class="form">
        <Card title="Join code" sub="Others tap Score a round → Join a live group, then scan this or type the code. Works for 24 hours.">
          <div class="code" style="font-size:40px;text-align:center">{s.code.slice(0, 3)} {s.code.slice(3)}</div>
          <div class="qr" style="width:200px" dangerouslySetInnerHTML={{ __html: qr }} />
        </Card>
        <Card title="Scoring" sub={`${live.methodOf(s.method)?.name}: ${live.methodOf(s.method)?.help}`}>
          <div>{s.roundType === 'WOODSMAN' ? 'Woodsman' : 'Big Game'} · {s.targetCount} targets{s.locationName ? ` · ${s.locationName}` : ''}</div>
        </Card>
        <Card title={expected ? `In the group (${s.members.length} of ${expected})` : `In the group (${s.members.length})`} sub="In scoring order.">
          {s.members.map(m => {
            // 3.2.23 (Pete): the name you gave them (this browser only), username underneath, and "Add a name".
            const me = m.memberId === s.myMemberId
            const under = me ? null : usernameUnder(m.name, m.archerId, names)
            return <div class="row between"><span><b>{me ? `${m.name} (you)` : displayName(m.name, m.archerId, names)}</b>
              {under && <div class="sub">{under}</div>}
              {!me && m.archerId && <div><span role="button" tabIndex={0} class="link" onClick={() => setNaming(m)}>{under ? 'Change name' : 'Add a name'}</span></div>}
              <div class="sub">{CLASS_NAMES[m.archerClass]} · {AGE_NAMES[m.ageGroup]} · {m.bowStyle}</div></span>
              <span class="sub">{m.kind === 'JOINED' && m.app === 'web' ? 'Web app' : ({ HOST: 'Host', JOINED: 'Own phone', FRIEND: 'Friend', GUEST: 'Guest' } as Record<string, string>)[m.kind]}</span></div>
          })}
        </Card>
        {problem && <div class="error">Can't reach the server ({problem}). Trying again…</div>}
        {host ? <>
          <button class="filled wide" disabled={busy || !everyoneIn} onClick={() => act(() => live.start(groupId))}>{busy ? 'Starting…' : 'Start scoring'}</button>
          {!everyoneIn && <><div>Waiting for {expected - s.members.length} more to join ({expected} in the group).</div>
            <button class="outlined" disabled={busy} onClick={() => setAsk('early')}>Start anyway</button>
            <div class="sub">Anyone joining later can still use the code, and anyone who drops out can join again to get their card back.</div></>}
          <button class="outlined" disabled={busy} onClick={() => setAsk('cancel')}>Cancel the group</button>
        </> : <>
          <div>Waiting for the host to start. Your phone opens scoring by itself.</div>
          <button class="outlined" disabled={busy} onClick={() => setAsk('cancel')}>Leave the group</button>
          {live.canTakeOver(s) && <button disabled={busy} onClick={() => setAsk('takeover')}>Host's phone gone? Take over as host</button>}

        </>}
      </main>
      {naming?.archerId && <NameArcherDialog username={naming.name} current={names[naming.archerId] ?? null}
        onSave={x => { setArcherName(naming.archerId!, x); setNaming(null) }} onClose={() => setNaming(null)} />}
      <Dialog open={ask === 'cancel'} title={host ? 'Cancel the group?' : 'Leave the group?'} onClose={() => setAsk(null)}
        actions={<><button onClick={() => setAsk(null)}>Keep</button><button onClick={() => { setAsk(null); act(async () => {
          if (host) await live.close(groupId); else await live.leave(groupId, false)
          const rs = await groupRounds(groupId)
          if (rs[0]) await deleteRound(rs[0])
          replace('/')
        }) }}>{host ? 'Cancel group' : 'Leave'}</button></>}>
        {host ? "The code stops working and the group's rounds are deleted from this phone." : 'Your round in this group is deleted from this phone.'}
      </Dialog>
      <Dialog open={ask === 'early'} title="Start without everyone?" onClose={() => setAsk(null)}
        actions={<><button onClick={() => setAsk(null)}>Wait</button><button onClick={() => { setAsk(null); act(() => live.start(groupId)) }}>Start</button></>}>
        {s.members.length} of {expected} are in: {s.members.map(m => m.memberId === s.myMemberId ? m.name : displayName(m.name, m.archerId, names)).join(', ')}. Anyone else can still join with the code.
      </Dialog>
      <HostGoneDialog s={s} names={names} onTakeOver={() => act(() => live.takeOver(groupId))} />
      <Dialog open={ask === 'takeover'} title="Take over as host?" onClose={() => setAsk(null)}
        actions={<><button onClick={() => setAsk(null)}>Cancel</button><button onClick={() => { setAsk(null); act(() => live.takeOver(groupId)) }}>Take over</button></>}>
        Only if the host's phone has stopped working or gone. Your phone keeps the group going; the host can join again with the code on any phone.
      </Dialog>
    </>
  )
}
