// Builds the help from help/content.mjs (3.2.56, Pete). Run from the repo root: node help/build.mjs
//  - app/src/main/assets/help.json   (Android, built into the app so it works with no signal)
//  - web/src/help.json               (web app, built in the same way)
//  - server/api/FieldArcheryApi/wwwroot/help/…  (the public full documentation: /help/ and /help/<topic>/)
import { writeFileSync, mkdirSync, rmSync, existsSync } from 'node:fs'
import { dirname, join } from 'node:path'
import { fileURLToPath } from 'node:url'
import { topics, screens } from './content.mjs'

const root = join(dirname(fileURLToPath(import.meta.url)), '..')
const site = 'https://fieldarcheryscoring.fnurble.co.uk'
const ids = new Set(topics.map(t => t.id))
for (const t of topics) for (const s of t.see ?? []) if (!ids.has(s)) throw new Error(`${t.id}: unknown see ${s}`)
for (const [k, v] of Object.entries(screens)) if (!ids.has(v)) throw new Error(`screen ${k}: unknown topic ${v}`)

// ---- The apps: body only, links turned into plain text, no pictures ----
const plain = s => s.replace(/\[([^\]]+)\]\([^)]+\)/g, '$1')
const appBlock = b => b.p ? { p: plain(b.p) } : b.h ? { h: b.h } : b.tip ? { tip: plain(b.tip) }
  : b.ul ? { ul: b.ul.map(plain) } : b.ol ? { ol: b.ol.map(plain) } : null
const app = {
  version: 1,
  screens,
  topics: topics.map(t => ({ id: t.id, title: t.title, summary: t.summary, body: t.body.map(appBlock).filter(Boolean), see: t.see ?? [] })),
}
const json = JSON.stringify(app, null, 1) + '\n'
for (const p of ['app/src/main/assets/help.json', 'web/src/help.json']) {
  mkdirSync(dirname(join(root, p)), { recursive: true })
  writeFileSync(join(root, p), json)
}

// ---- The website ----
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;')
const inline = s => esc(s)
  .replace(/\*\*([^*]+)\*\*/g, '<b>$1</b>')
  .replace(/\[([^\]]+)\]\(([^)]+)\)/g, (_, t, u) => `<a href="${u}">${t}</a>`)
const html = b => b.p ? `<p>${inline(b.p)}</p>` : b.h ? `<h2>${esc(b.h)}</h2>` : b.tip ? `<p class="tip">${inline(b.tip)}</p>`
  : b.ul ? `<ul>${b.ul.map(x => `<li>${inline(x)}</li>`).join('')}</ul>` : b.ol ? `<ol>${b.ol.map(x => `<li>${inline(x)}</li>`).join('')}</ol>`
  : b.img ? `<figure><img src="/help/img/${b.img}" alt="${esc(b.alt)}" width="432" height="758" loading="lazy"><figcaption>${esc(b.caption ?? '')}</figcaption></figure>`
  : ''

const css = `
  :root { --green:#2e5d34; --green-dark:#1f4224; --soft:#e3eedf; --bg:#f4f7f1; --text:#1d2a1f; --sub:#4c5a4e; }
  * { box-sizing:border-box } body { margin:0; font-family:system-ui,-apple-system,"Segoe UI",Roboto,sans-serif; color:var(--text); background:var(--bg); line-height:1.6 }
  a { color:var(--green) } header { background:var(--green); color:#fff } header .wrap { display:flex; align-items:center; gap:12px; padding:14px 20px }
  header a { color:#fff; text-decoration:none; font-weight:600 } header img { width:32px; height:32px; border-radius:8px }
  header nav { margin-left:auto; display:flex; gap:18px; font-size:.95rem }
  .wrap { max-width:1080px; margin:0 auto } .layout { display:grid; grid-template-columns:240px 1fr; gap:32px; padding:28px 20px 48px }
  aside ol { list-style:none; padding:0; margin:0; position:sticky; top:16px } aside li a { display:block; padding:6px 10px; border-radius:8px; text-decoration:none; color:var(--text) }
  aside li a.on { background:var(--soft); color:var(--green-dark); font-weight:600 } aside li a:hover { background:#eaf2e7 }
  main { background:#fff; border-radius:18px; padding:28px 32px; min-width:0 } h1 { margin:0 0 6px; color:var(--green-dark); font-size:2rem; line-height:1.2 }
  .summary { color:var(--sub); margin:0 0 20px; font-size:1.05rem } h2 { color:var(--green-dark); font-size:1.25rem; margin:28px 0 8px }
  li { margin:4px 0 } .tip { background:var(--soft); border-radius:12px; padding:12px 16px }
  figure { margin:20px 0; } figure img { width:240px; max-width:70vw; height:auto; border-radius:22px; border:6px solid #13281a; display:block }
  figcaption { color:var(--sub); font-size:.9rem; margin-top:6px } .see { margin-top:32px; padding-top:16px; border-top:1px solid #e1e8de }
  .cards { display:grid; grid-template-columns:repeat(auto-fit,minmax(220px,1fr)); gap:14px; margin-top:16px }
  .cards a { display:block; background:var(--soft); border-radius:14px; padding:16px; text-decoration:none; color:var(--text) } .cards a b { color:var(--green-dark) }
  .cards a span { display:block; color:var(--sub); font-size:.92rem; margin-top:4px } .nav { display:flex; justify-content:space-between; gap:12px; margin-top:28px; flex-wrap:wrap }
  footer { color:var(--sub); font-size:.9rem; text-align:center; padding:0 20px 32px }
  header nav a { white-space:nowrap } @media (max-width:520px) { header .wrap > a:nth-child(2) { display:none } }
  @media (max-width:760px) { .layout { grid-template-columns:1fr; padding:16px 12px 32px } aside { order:2 } main { padding:20px 18px } header nav { gap:12px; font-size:.88rem } }
`
const page = ({ title, description, path, content, current }) => `<!DOCTYPE html>
<html lang="en-GB">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(title)}</title>
<meta name="description" content="${esc(description)}">
<link rel="canonical" href="${site}${path}">
<meta name="theme-color" content="#2e5d34">
<link rel="icon" href="/site/icon.svg" type="image/svg+xml">
<link rel="apple-touch-icon" href="/site/apple-touch-icon.png">
<meta property="og:type" content="article">
<meta property="og:site_name" content="Field Archery Scoring">
<meta property="og:title" content="${esc(title)}">
<meta property="og:description" content="${esc(description)}">
<meta property="og:image" content="${site}/site/share.png">
<!-- Generated by help/build.mjs from help/content.mjs: edit those, not this file. -->
<style>${css}</style>
</head>
<body>
<header><div class="wrap"><a href="/"><img src="/site/icon-192.png" alt="" width="32" height="32"></a><a href="/">Field Archery Scoring</a>
<nav><a href="/help/">Help</a><a href="/app/">Web app</a><a href="https://play.google.com/store/apps/details?id=uk.co.fieldarcheryscoring">Google Play</a></nav></div></header>
<div class="wrap layout">
<aside><ol><li><a href="/help/"${current === '' ? ' class="on"' : ''}>All help topics</a></li>${topics.map(t => `<li><a href="/help/${t.id}/"${current === t.id ? ' class="on"' : ''}>${esc(t.title)}</a></li>`).join('')}</ol></aside>
<main>
${content}
</main>
</div>
<footer>Field Archery Scoring · <a href="/privacy">Privacy policy</a> · <a href="mailto:fieldarcheryscoring@gmail.com">fieldarcheryscoring@gmail.com</a><br>Not affiliated with or endorsed by the National Field Archery Society (NFAS).</footer>
</body>
</html>
`

const out = join(root, 'server/api/FieldArcheryApi/wwwroot/help')
for (const t of topics) { const d = join(out, t.id); if (existsSync(d)) rmSync(d, { recursive: true }) }
mkdirSync(out, { recursive: true })
writeFileSync(join(out, 'index.html'), page({
  title: 'Help – Field Archery Scoring',
  description: 'How to use Field Archery Scoring: scoring NFAS Big Game and Woodsman rounds, live groups, stats, handicaps, shoot locations and more.',
  path: '/help/', current: '',
  content: `<h1>Help and documentation</h1><p class="summary">Everything about scoring NFAS rounds with Field Archery Scoring, on Android, iPhone or a computer.</p>
<div class="cards">${topics.map(t => `<a href="/help/${t.id}/"><b>${esc(t.title)}</b><span>${esc(t.summary)}</span></a>`).join('')}</div>`,
}))
topics.forEach((t, i) => {
  const prev = topics[i - 1], next = topics[i + 1]
  const see = (t.see ?? []).map(id => topics.find(x => x.id === id))
  mkdirSync(join(out, t.id), { recursive: true })
  writeFileSync(join(out, t.id, 'index.html'), page({
    title: `${t.title} – Field Archery Scoring help`,
    description: t.summary,
    path: `/help/${t.id}/`, current: t.id,
    content: `<h1>${esc(t.title)}</h1><p class="summary">${esc(t.summary)}</p>
${[...t.body, ...(t.more ?? [])].map(html).join('\n')}
${see.length ? `<p class="see">See also: ${see.map(s => `<a href="/help/${s.id}/">${esc(s.title)}</a>`).join(' · ')}</p>` : ''}
<div class="nav">${prev ? `<a href="/help/${prev.id}/">‹ ${esc(prev.title)}</a>` : '<span></span>'}${next ? `<a href="/help/${next.id}/">${esc(next.title)} ›</a>` : ''}</div>`,
  }))
})
console.log(`help: ${topics.length} topics → app, web app and ${topics.length + 1} web pages`)
