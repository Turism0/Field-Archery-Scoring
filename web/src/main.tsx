import { SystemPage } from './ui/Info'
import { HelpList, HelpTopic } from './ui/Help'
import { render } from 'preact'
import './styles.css'
import { Toasts, useDesktop, useRoute } from './ui/common'
import { Shell } from './ui/Shell'
import { Dashboard, PhoneOnly } from './ui/Dashboard'
import { PaperEntry } from './ui/PaperEntry'
import { Home } from './ui/Home'
import { AccountScreen, ProfileScreen } from './ui/Account'
import { History } from './ui/History'
import { NewRound } from './ui/NewRound'
import { RoundTypeScreen, ScoreRound } from './ui/ScoreRound'
import { Scoring } from './ui/Scoring'
import { Scorecard } from './ui/Scorecard'
import { Join, Lobby } from './ui/Live'
import { Stats } from './ui/Stats'
import { Handicaps } from './ui/Handicap'
import { ArrowsEdit, BowEdit, EquipmentScreen } from './ui/Equipment'
import { FriendRounds, FriendScorecard, Friends, Offer } from './ui/Friends'
import { LocationMap, LocationPageScreen } from './ui/Locations'
import { EditRound } from './ui/EditRound'
import { Admin, AdminDuplicates, AdminHandicap, AdminLocations } from './ui/Admin'
import { startAutoSync } from './data/rounds'
import { askToPersist } from './data/db'

function Screen({ parts, q }: { parts: string[]; q: URLSearchParams }) {
  const desktop = useDesktop()
  switch (parts[0]) {
    case 'account': return <><AccountScreen /></>
    case 'profile': return <><ProfileScreen /></>
    case 'history': return <><History /></>
    case 'new': case 'add': return desktop ? <PaperEntry key="new" /> : <NewRound type={q.get('type') === 'WOODSMAN' ? 'WOODSMAN' : 'BIG_GAME'} />
    case 'start': return desktop ? <PaperEntry key="new" /> : <ScoreRound />
    case 'type': return desktop ? <PaperEntry key="new" /> : <RoundTypeScreen />
    case 'grid': return desktop ? <PaperEntry key={parts[1]} id={parts[1]} /> : <Scoring id={parts[1]} />
    case 'score': return desktop ? <PaperEntry key={parts[1]} id={parts[1]} /> : <Scoring id={parts[1]} target={Number(q.get('t')) || undefined} />
    case 'card': return <><Scorecard id={parts[1]} /></>
    case 'join': return desktop ? <PhoneOnly /> : <Join code={q.get('code') ?? ''} />
    case 'lobby': return desktop ? <PhoneOnly /> : <Lobby groupId={parts[1]} />
    case 'stats': return <><Stats /></>
    case 'handicap': return <><Handicaps tab={Number(q.get('tab')) || 0} champs={q.get('champs') ?? undefined} /></>
    case 'equipment': return <><EquipmentScreen /></>
    case 'bow': return <><BowEdit key={parts[1]} id={parts[1]} /></>
    case 'arrows': return <><ArrowsEdit key={parts[1]} id={parts[1]} /></>
    case 'friends': return <><Friends /></>
    case 'friend': return <><FriendRounds id={parts[1]} name={q.get('name') ?? ''} /></>
    case 'friendcard': return <><FriendScorecard id={parts[1]} roundId={parts[2]} name={q.get('name') ?? ''} /></>
    case 'offer': return <><Offer roundId={parts[1]} /></>
    case 'map': return <><LocationMap pick={q.get('pick') ?? undefined} place={q.get('place') ?? undefined} move={q.get('move') === '1'} venue={q.get('venue') ?? undefined} /></>
    case 'location': return <><LocationPageScreen id={parts[1]} startYear={Number(q.get('year')) || null} /></>
    case 'edit': return <><EditRound id={parts[1]} /></>
    case 'championships': return <><Handicaps /></>   // 3.2.35: now a tab under Handicaps
    case 'system': return <><SystemPage /></>
    case 'help': return parts[1] ? <HelpTopic key={parts[1]} id={parts[1]} /> : <HelpList />   // 3.2.56
    case 'admin': return <>{parts[1] === 'duplicates' ? <AdminDuplicates /> : parts[1] === 'locations' ? <AdminLocations /> : parts[1] === 'handicap' ? <AdminHandicap /> : <Admin />}</>
    default: return desktop ? <Dashboard /> : <Home />
  }
}

/** The website's address (2.6.03). A copy installed from the old address says where it's gone. */
const PUBLIC_HOST = 'fieldarcheryscoring.fnurble.co.uk'
function Moved() {
  if (location.hostname !== 'fieldarchery.fnurble.co.uk') return null
  const url = `https://${PUBLIC_HOST}/app/`
  return (
    <div class="banner bad moved">
      <b>The web app has moved to {PUBLIC_HOST}</b>
      <span>Please move to the new address. Tap Sync on Home so your rounds are on the server, then open
        the new address (and on a phone, Add to Home Screen again and remove this one). Sign in there and your rounds come back.</span>
      <a href={url}>Open {url}</a>
    </div>
  )
}

function App() {
  const route = useRoute()
  const desktop = useDesktop()
  const [path, query] = route.split('?')
  const parts = path.split('/').filter(Boolean)
  const screen = <Screen parts={parts} q={new URLSearchParams(query ?? '')} />
  return <><Moved />{desktop ? <Shell section={parts[0] ?? ''}>{screen}</Shell> : screen}<Toasts /></>
}

render(<App />, document.getElementById('app')!)
startAutoSync()
askToPersist()
