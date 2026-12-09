// 3.2.56 (Pete): help, built into the web app so it works with no signal. The text is src/help.json, made by
// `node help/build.mjs` from help/content.mjs (the same source as the Android app's help and the website's /help pages).
import type { ComponentChildren } from 'preact'
import help from '../help.json'
import { Bar, go, useDesktop } from './common'

type Block = { p?: string; h?: string; tip?: string; ul?: string[]; ol?: string[] }
interface Topic { id: string; title: string; summary: string; body: Block[]; see: string[] }
const topics = help.topics as Topic[]

/** The website's full documentation (same topics, with more detail and pictures). */
const SITE = '/help/'

/** **bold** in the help text. */
function Rich({ text }: { text: string }) {
  const parts = text.split('**')
  return <>{parts.map((s, i) => i % 2 ? <b>{s}</b> : s)}</>
}

function SiteLink({ path, children }: { path: string; children: ComponentChildren }) {
  return <p><a href={path} target="_blank" rel="noopener">{children}</a></p>
}

export function HelpList() {
  return (
    <>
      <Bar title="Help" />
      <main>
        <div class="grid2">
          {topics.map(t => (
            <button class="tile" onClick={() => go(`/help/${t.id}`)}>
              <span class="grow"><b>{t.title}</b><span class="sub">{t.summary}</span></span><span>›</span>
            </button>
          ))}
        </div>
        <SiteLink path={SITE}>Full documentation, with pictures, on the website ›</SiteLink>
      </main>
    </>
  )
}

export function HelpTopic({ id }: { id: string }) {
  const desktop = useDesktop()
  const t = topics.find(x => x.id === id)
  if (!t) return <><Bar title="Help" /><main><p>This help topic isn't in this version of the web app.</p></main></>
  const see = t.see.map(s => topics.find(x => x.id === s)).filter((x): x is Topic => !!x)
  return (
    <>
      <Bar title={t.title}><button onClick={() => go('/help')}>All help</button></Bar>
      <main class="narrow help-topic">
        <p class="sub">{t.summary}</p>
        {t.body.map(b =>
          b.h ? <h3>{b.h}</h3>
          : b.p ? <p><Rich text={b.p} /></p>
          : b.tip ? <div class="card low"><Rich text={b.tip} /></div>
          : b.ul ? <ul>{b.ul.map(x => <li><Rich text={x} /></li>)}</ul>
          : b.ol ? <ol>{b.ol.map(x => <li><Rich text={x} /></li>)}</ol>
          : null)}
        {see.length > 0 && <p class="sub">See also: {see.map((s, i) => <>{i > 0 && ' · '}<a href={`#/help/${s.id}`}>{s.title}</a></>)}</p>}
        <SiteLink path={`${SITE}${t.id}/`}>{desktop ? 'Full documentation for this topic, with pictures ›' : 'More detail, with pictures, on the website ›'}</SiteLink>
      </main>
    </>
  )
}
