// Pre-renders the web apps' formula pages (math formulas, equations) and PUBLISHES them to Supabase, so Slate reads one
// copy instead of a bundled one: an edit in a web project reaches Slate with `node tools/prerender/build.mjs`, no APK.
//
//   node tools/prerender/build.mjs [--dry] [--only=sql | --only=er | --only=prog]
//
// Needs the two web projects checked out next to Slate (GENERAL_QUIZ / ICT_QUIZ override the paths), Node, Google Chrome,
// and each web project's SUPABASE_SERVICE_ROLE_KEY in its .env.local. Rows go to `content_blobs` (kind `web`):
//   general / web/math               { sections, html }
//   general / web/english            { sections, html }
//   ict     / web/equation_<topic>   { id, groups, equations, html }
// Static support files (KaTeX css + fonts, the page stylesheets and scripts) are code, not content: they are still written to
// app/src/main/assets/web and ship with the app.
//
// What it does:
//  1. bundles the web components with esbuild (stubbing their app-only imports) and renders them to static markup, with
//     cover mode forced ON so every coverable element carries its "covered" class (a controller script turns it on/off);
//  2. lets headless Chrome run the web's own uid logic over the markup, so each Important-able card gets data-uid;
//  3. uploads the markup, and copies KaTeX's CSS/fonts and the page stylesheets.
import { createRequire } from 'node:module'
import { execFileSync } from 'node:child_process'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { pathToFileURL } from 'node:url'

const HOME = os.homedir()
const GQ = process.env.GENERAL_QUIZ || `${HOME}/Projects/Self/Quiz/general-quiz`
const IQ = process.env.ICT_QUIZ || `${HOME}/Projects/Self/Quiz/ict-quiz`
const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '../..')
const OUT = `${ROOT}/app/src/main/assets`
const TMP = fs.mkdtempSync(path.join(os.tmpdir(), 'slate-prerender-'))
const esbuild = createRequire(`${IQ}/package.json`)('esbuild')

fs.mkdirSync(`${OUT}/web`, { recursive: true })

const DRY = process.argv.includes('--dry')
/** Rows to publish, per project. */
const rows = { general: [], ict: [] }

/** Bundle JSX (entry source given as text) against one web project's node_modules, then import the result. */
async function run(entry, project, stubs) {
  const stubPlugin = {
    name: 'stubs',
    setup(b) {
      for (const [re, contents] of stubs) {
        b.onResolve({ filter: re }, (a) => ({ path: a.path, namespace: 'stub' }))
        b.onLoad({ filter: re, namespace: 'stub' }, () => ({ contents, loader: 'jsx', resolveDir: project }))
      }
    },
  }
  const result = await esbuild.build({
    stdin: { contents: entry, resolveDir: project, loader: 'jsx', sourcefile: 'entry.jsx' },
    bundle: true, platform: 'node', format: 'cjs', write: false, jsx: 'automatic', logLevel: 'error',
    nodePaths: [`${project}/node_modules`],
    loader: { '.js': 'jsx', '.css': 'empty' },
    define: { 'import.meta.env': '{}', 'process.env.NODE_ENV': '"production"' },
    plugins: [stubPlugin],
  })
  // CommonJS, not ESM: React's server renderer needs Node built-ins that an ES bundle cannot require().
  const file = path.join(TMP, `bundle-${Math.random().toString(36).slice(2)}.cjs`)
  fs.writeFileSync(file, result.outputFiles[0].text)
  const m = await import(pathToFileURL(file).href)
  return m.default ?? m
}

/** Runs [script] over [html] in headless Chrome and returns the resulting body markup. */
function inChrome(html, script) {
  const page = path.join(TMP, `page-${Math.random().toString(36).slice(2)}.html`)
  fs.writeFileSync(page, `<!doctype html><meta charset="utf-8"><body><div id="root">${html}</div><script>${script}\n` +
    `document.getElementById('root').insertAdjacentHTML('afterbegin','<!--S-->');document.getElementById('root').insertAdjacentHTML('beforeend','<!--E-->');</script></body>`)
  const dom = execFileSync('google-chrome', ['--headless=new', '--no-sandbox', '--disable-gpu', '--virtual-time-budget=3000', '--dump-dom', pathToFileURL(page).href],
    { encoding: 'utf8', maxBuffer: 256 * 1024 * 1024 })
  // The markers also appear as plain text inside the helper <script> that follows the content, so take the first end
  // marker after the start marker, not the last one in the document.
  const a = dom.indexOf('<!--S-->'), b = a < 0 ? -1 : dom.indexOf('<!--E-->', a)
  if (a < 0 || b < 0) throw new Error('Chrome step produced no markup')
  return dom.slice(a + 8, b)
}

// ── Math formulas (general-quiz) ─────────────────────────────────────────────
async function math() {
  const sec = `${GQ}/src/components/utility/math-formulas/sections`
  const names = fs.readdirSync(sec).filter((f) => f.endsWith('.jsx')).map((f) => f.replace('.jsx', ''))
  // The page renders them in SECTIONS order; map section ids to components by the order they are imported there.
  const page = fs.readFileSync(`${GQ}/src/components/utility/MathFormulas.jsx`, 'utf8')
  const order = [...page.matchAll(/<(\w+Section) \/>/g)].map((m) => m[1])
  const entry = `
    import { renderToStaticMarkup } from 'react-dom/server'
    import { CoverProvider } from '${GQ}/src/components/utility/math-formulas/MathFormulaHelpers.jsx'
    import { SECTIONS } from '${GQ}/src/data/utility/mathFormulasData.js'
    ${names.map((n) => `import ${n} from '${sec}/${n}.jsx'`).join('\n')}
    const all = { ${names.join(', ')} }
    const order = ${JSON.stringify(order)}
    export const sections = SECTIONS
    export const html = renderToStaticMarkup(<CoverProvider value={true}>{order.map(n => { const C = all[n]; return <C key={n} /> })}</CoverProvider>)
  `
  const mod = await run(entry, GQ, [
    [/ImportantContext\.jsx$/, `export const useImportantContext = () => ({ value: new Set(), add() {}, remove() {}, toggle() {} })`],
  ])
  // The web derives each card's identity in the browser (section id + card title -> hash); do the same, with the same code.
  // Highlights: each card is a root (the same uid) and its blocks are tagged by the web's own code, so a mark made on
  // either side lands on the same block key.
  const qid = fs.readFileSync(`${GQ}/src/lib/qid.js`, 'utf8').replace(/export /g, '')
  const mhl = fs.readFileSync(`${GQ}/src/lib/mathHighlight.js`, 'utf8').replace(/export /g, '')
  const body = inChrome(mod.html, `${qid}\n${mhl}
    document.querySelectorAll('.mf-card').forEach(function (card) {
      if (!card.querySelector(':scope > .mf-imp-btn')) return;
      var sectionId = (card.closest('.mf-section') || {}).id || '';
      var t = card.querySelector('.mf-card-title');
      var uid = mathUidOfText(sectionId + '::' + ((t && t.textContent) || card.textContent || ''));
      card.setAttribute('data-uid', uid);
      card.setAttribute('data-hl-root', uid);
      tagMathBlocks(card, mathUidOfText);
      tagMathRows(card, mathUidOfText, uid);
    });
    tagMathExtras(document.getElementById('root'), mathUidOfText);`)
  rows.general.push({ kind: 'web', key: 'math', sort_order: 0, payload: { sections: mod.sections, html: body } })
  const cards = (body.match(/data-uid="/g) || []).length
  const extras = (body.match(/data-hl-root="/g) || []).length - cards
  const blocks = (body.match(/data-hl-block="/g) || []).length
  const rowStars = (body.match(/data-row-uid="/g) || []).length
  console.log(`math: ${mod.sections.length} sections, ${cards} markable cards (${rowStars} single-formula stars) + ${extras} other highlight roots, ${blocks} highlight blocks, ${(body.length / 1024).toFixed(0)} KB`)
}

// ── English notes (general-quiz) ─────────────────────────────────────────────
// The web renders content_blobs utility/english with EnglishSections.jsx; render that same component over the same data
// (the repo's source file, which sync-static.mjs uploads) and tag the cards with the web's 'e' uids.
async function english() {
  const entry = `
    import { renderToStaticMarkup } from 'react-dom/server'
    import EnglishSections from '${GQ}/src/components/utility/english/EnglishSections.jsx'
    import { EN_SECTIONS } from '${GQ}/src/data/utility/englishData.js'
    export const sections = EN_SECTIONS.map(({ id, label, icon, color }) => ({ id, label, icon, color }))
    export const html = renderToStaticMarkup(<EnglishSections sections={EN_SECTIONS} />)
  `
  const mod = await run(entry, GQ, [
    [/ImportantContext\.jsx$/, `export const useImportantContext = () => ({ value: new Set(), add() {}, remove() {}, toggle() {} })`],
  ])
  const qid = fs.readFileSync(`${GQ}/src/lib/qid.js`, 'utf8').replace(/export /g, '')
  const mhl = fs.readFileSync(`${GQ}/src/lib/mathHighlight.js`, 'utf8').replace(/export /g, '')
  const body = inChrome(mod.html, `${qid}\n${mhl}
    document.querySelectorAll('.mf-card').forEach(function (card) {
      if (!card.querySelector(':scope > .mf-imp-btn')) return;
      var sectionId = (card.closest('.mf-section') || {}).id || '';
      var t = card.querySelector('.mf-card-title');
      var uid = englishUidOfText(sectionId + '::' + ((t && t.textContent) || card.textContent || ''));
      card.setAttribute('data-uid', uid);
      card.setAttribute('data-hl-root', uid);
      tagMathBlocks(card, englishUidOfText);
    });
    tagMathExtras(document.getElementById('root'), englishUidOfText);`)
  rows.general.push({ kind: 'web', key: 'english', sort_order: 0, payload: { sections: mod.sections, html: body } })
  // Not adapted for the app (colours come from the injected palette), so always refreshed from the web.
  fs.copyFileSync(`${GQ}/src/components/utility/english/EnglishNotes.css`, `${OUT}/web/english.css`)
  const cards = (body.match(/data-uid="/g) || []).length
  console.log(`english: ${mod.sections.length} sections, ${cards} markable cards, ${(body.match(/data-hl-block="/g) || []).length} highlight blocks, ${(body.length / 1024).toFixed(0)} KB`)
}

// ── Equations (ict-quiz) ─────────────────────────────────────────────────────
async function equations() {
  const entry = `
    import { renderToStaticMarkup } from 'react-dom/server'
    import { CompareTable, CoverProvider, EqRow, IMP_CSS, ImpStar, Mem, RowStarCtx, Symbols } from '${IQ}/src/components/equation/EquationHelpers.jsx'
    import { DIAGRAMS } from '${IQ}/src/components/equation/diagrams/index.js'
    import cn from '${IQ}/src/data/equation/computer_network.js'
    import os from '${IQ}/src/data/equation/operating_system.js'
    import tc from '${IQ}/src/data/equation/telecommunication.js'
    import dsa from '${IQ}/src/data/equation/dsa.js'
    import mp from '${IQ}/src/data/equation/microprocessor.js'
    import uc from '${IQ}/src/data/equation/unit_conversion.js'
    import { uidFor } from '${IQ}/src/lib/qid.js'
    const hl = () => undefined
    const topics = { computer_network: cn, operating_system: os, telecommunication: tc, dsa, microprocessor: mp, unit_conversion: uc }
    function Group({ g, i, topic }) {
      const Diagram = DIAGRAMS[g.diagram]
      return (
        <section className="eq-group" id={'eq-' + g.id} data-uid={uidFor('equation', topic + '/' + g.id)}>
          <header className="eq-group-head">
            <span className="eq-group-num">{i + 1}</span>
            <div><h2 className="eq-group-title">{g.title}</h2>{g.sub && <p className="eq-group-sub">{g.sub}</p>}</div>
            <ImpStar on={false} />
          </header>
          <RowStarCtx.Provider value={{ important: new Set(), uidOf: (k) => uidFor('equation', topic + '/' + g.id + '/' + k), toggle() {} }}>
          <div className="eq-card" data-hl-root={uidFor('equation', topic + '/' + g.id)}>
            {Diagram && (<figure className="eq-diagram"><div className="eq-diagram-scroll"><Diagram /></div>
              {g.caption && <figcaption data-hl-block="caption">{g.caption}</figcaption>}</figure>)}
            {g.symbols?.length > 0 && <Symbols items={g.symbols} hl={hl} />}
            {g.table && <CompareTable table={g.table} hl={hl} />}
            <div className="eq-list">{g.equations.map(eq => <EqRow key={eq.name} eq={eq} hl={hl} />)}</div>
            {g.mnemonic && <Mem><span data-hl-block="mnemonic">{g.mnemonic}</span></Mem>}
          </div>
          </RowStarCtx.Provider>
        </section>
      )
    }
    export const out = Object.fromEntries(Object.entries(topics).map(([id, data]) => [id, {
      groups: data.groups.map(g => ({ id: g.id, title: g.title, equations: g.equations.length })),
      html: '<style>' + IMP_CSS + '</style>' + renderToStaticMarkup(<CoverProvider value={true}>{data.groups.map((g, i) => <Group key={g.id} g={g} i={i} topic={id} />)}</CoverProvider>),
    }]))
  `
  const mod = await run(entry, IQ, [
    [/shared\/HighlightableText\.jsx$/, `export default function HighlightableText({ as: As = 'span', className, block, text, highlights, ...rest }) { return <As className={className} data-hl-block={block} {...rest}>{text}</As> }`],
    [/lib\/highlightSync\.js$/, `export const DEFAULT_COLOR = 'mint'`],
  ])
  Object.entries(mod.out).forEach(([id, t], i) => {
    rows.ict.push({
      kind: 'web', key: `equation_${id}`, sort_order: i,
      payload: { id, groups: t.groups, equations: t.groups.reduce((n, g) => n + g.equations, 0), html: t.html },
    })
    console.log(`equation ${id}: ${t.groups.length} groups, ${(t.html.length / 1024).toFixed(0)} KB`)
  })
}

// ── SQL Lab (ict-quiz) ───────────────────────────────────────────────────────
// Every lesson with all its steps shown, each version in its own block (sql.js switches them). The pictures size their
// boxes from canvas-measured text, so they are drawn in Chrome, not in Node, with the same JetBrains Mono file Slate
// ships — the measured widths then match what the WebView draws.
async function sqlLab(topic, order) {
  const data = JSON.parse(fs.readFileSync(`${IQ}/src/data/sql/${topic}.json`, 'utf8'))
  const entry = `
    import { createRoot } from 'react-dom/client'
    import { flushSync } from 'react-dom'
    import { BookOpen, Database, Eye, ListChecks, Star, TriangleAlert } from 'lucide-react'
    import SqlViz, { SqlTableSvg } from '${IQ}/src/components/sql/SqlViz.jsx'
    import { highlightCode } from '${IQ}/src/lib/highlight.js'
    import data from '${IQ}/src/data/sql/${topic}.json'
    import { uidFor } from '${IQ}/src/lib/qid.js'
    const PHASE = { inner: 'INNER', rewrite: 'REPLACE', outer: 'OUTER', row: 'PER ROW', concept: 'IDEA' }
    const Code = ({ code }) => <code className="sl-code-inline" dangerouslySetInnerHTML={{ __html: highlightCode(code, 'sql') }} />
    const Query = ({ query }) => (
      <div className="sl-editor">
        <div className="sl-editor-bar"><span className="sl-dot" /><span className="sl-dot" /><span className="sl-dot" /><span className="sl-editor-name">query.sql</span></div>
        <pre className="sl-editor-body">{query.split('\\n').map((l, i) => (
          <div key={i} className="sl-line"><span className="sl-ln">{i + 1}</span><span className="sl-lc" dangerouslySetInnerHTML={{ __html: highlightCode(l, 'sql') || ' ' }} /></div>
        ))}</pre>
      </div>
    )
    // data-hl-block keys are the web's (SqlMode.jsx), so highlights made on either side land on the same text.
    const Step = ({ s, n, vp }) => (
      <section className={'sl-step sl-ph-' + s.phase}>
        <div className="sl-step-rail"><span className="sl-step-num">{n}</span></div>
        <div className="sl-step-body">
          <div className="sl-step-head"><span className="sl-phase">{PHASE[s.phase]}</span><h3 className="sl-step-title">{s.label}</h3></div>
          {s.sql && <div className="sl-step-sql"><Code code={s.sql} /></div>}
          {s.pseudo && <pre className="sl-pseudo" data-hl-block={vp + 's' + n + '.pseudo'}>{s.pseudo}</pre>}
          {s.notes?.length > 0 && <ul className="sl-notes">{s.notes.map((t, i) => <li key={i}><span data-hl-block={vp + 's' + n + '.note' + i}>{t}</span></li>)}</ul>}
          <SqlViz viz={s.viz} layout="v" />
        </div>
      </section>
    )
    function Lesson({ l, n, total, first }) {
      const section = data.sections.find(s => s.id === l.section)
      const vs = l.versions || [l]
      return (
        <article className="sl-lesson" data-lesson={l.id} data-hl-root={uidFor('sql', data.topic + ' / ' + l.id)}>
          <div className="sl-meta">
            {l.kind === 'intro'
              ? <span className="sl-count sl-count-intro"><BookOpen size={12} /> কীভাবে চলে</span>
              : <span className="sl-count">QUERY {String(n).padStart(2, '0')} / {total}</span>}
            <span className={'sl-level sl-lv-' + l.level}>{section?.title}</span>
            <span className="sl-concept">{l.concept}</span>
          </div>
          <h1 className="sl-title">{l.title}</h1>
          <div className="sl-question"><div className="sl-q-head"><span className="sl-q-label">Question</span></div><p data-hl-block="question">{l.question}</p></div>
          <div className="sl-schema">{(l.tables || Object.keys(data.tables)).map(t => (
            <div key={t} className="sl-schema-row"><span className="sl-schema-t">{t}</span> ({data.tables[t].columns.join(', ')})</div>
          ))}</div>
          <details className="sl-data">
            <summary className="sl-data-toggle"><Database size={14} /> Sample tables</summary>
            <div className="sl-data-tables">{(l.tables || Object.keys(data.tables)).map(t => <SqlTableSvg key={t} name={t} table={data.tables[t]} />)}</div>
          </details>
          {l.versions && (
            <div className="sl-vers">{l.versions.map((v, i) => (
              <div key={i} role="tab" className={'sl-ver' + (i ? '' : ' is-on')} data-v={i}>
                <span className="sl-ver-n">V{i + 1}</span><span className="sl-ver-label">{v.label}</span>
                <button type="button" className="sl-pref" aria-pressed="false" aria-label={'Mark V' + (i + 1) + ' as preferred'}><Star size={15} /></button>
              </div>
            ))}</div>
          )}
          {vs.map((v, k) => {
            const traps = [...(v.trap || []), ...(l.versions ? l.trap || [] : [])]
            const vp = l.versions && k ? 'v' + (k + 1) + '.' : ''
            return (
              <div key={k} className="sl-version" data-v={k} hidden={k > 0}>
                <Query query={v.query} />
                <div className="sl-steps-head"><h2><ListChecks size={16} /> ধাপে ধাপে</h2></div>
                <div className="sl-steps">{v.steps.map((s, i) => <Step key={i} s={s} n={i + 1} vp={vp} />)}</div>
                <section className="sl-answer"><h2><Eye size={16} /> Final output</h2><SqlTableSvg table={v.answer} /></section>
                {traps.length > 0 && <section className="sl-trap"><h2><TriangleAlert size={16} /> Exam trap</h2><ul>{traps.map((t, i) => <li key={i}><span data-hl-block={vp + 'trap' + i}>{t}</span></li>)}</ul></section>}
              </div>
            )
          })}
          {first && data.rules?.length > 0 && <section className="sl-rules"><h2>তিনটা নিয়ম মনে রাখো</h2><ol>{data.rules.map((r, i) => <li key={i}>{r}</li>)}</ol></section>}
        </article>
      )
    }
    let q = 0
    const total = data.lessons.filter(l => l.kind !== 'intro').length
    document.fonts.load("12px 'JetBrains Mono'").then(() => {
      flushSync(() => createRoot(document.getElementById('sl')).render(
        <>{data.lessons.map((l, i) => <Lesson key={l.id} l={l} n={l.kind === 'intro' ? null : ++q} total={total} first={i === 0} />)}</>
      ))
    })
  `
  const built = await esbuild.build({
    stdin: { contents: entry, resolveDir: IQ, loader: 'jsx', sourcefile: 'sql-entry.jsx' },
    bundle: true, platform: 'browser', format: 'iife', write: false, jsx: 'automatic', logLevel: 'error', minify: true,
    nodePaths: [`${IQ}/node_modules`], loader: { '.js': 'jsx', '.css': 'empty' },
    define: { 'process.env.NODE_ENV': '"production"' },
  })
  const font = pathToFileURL(`${OUT}/web/fonts/jetbrains_mono_regular.ttf`).href
  const script = `var st=document.createElement('style');st.textContent="@font-face{font-family:'JetBrains Mono';src:url(${font})}";document.head.appendChild(st);\n` +
    built.outputFiles[0].text.replace(/<\/script/gi, '<\\/script')
  const dom = inChrome('<div id="sl"></div>', script)
  const html = {}
  // Each lesson keeps its <article> (it carries data-hl-root, the lesson's highlight uid).
  for (const m of dom.matchAll(/<article class="sl-lesson" data-lesson="([^"]+)"[^>]*>[\s\S]*?<\/article>/g)) html[m[1]] = m[0]
  const missing = data.lessons.filter(l => !html[l.id]).map(l => l.id)
  if (missing.length) throw new Error('SQL Lab: no markup for ' + missing.join(', '))
  let q = 0
  rows.ict.push({
    kind: 'web', key: `sql_${data.topic}`, sort_order: order,
    payload: {
      id: data.topic, name: data.name, sections: data.sections,
      lessons: data.lessons.map(l => ({ id: l.id, kind: l.kind || 'query', section: l.section, title: l.title, concept: l.concept, n: l.kind === 'intro' ? null : ++q, versions: l.versions?.length || 1 })),
      html,
    },
  })
  const kb = Object.values(html).reduce((a, h) => a + h.length, 0) / 1024
  console.log(`sql ${data.topic}: ${data.lessons.length} lessons (${q} queries), ${kb.toFixed(0)} KB`)
}

// ── ER & UML (ict-quiz) ──────────────────────────────────────────────────────
// Same row shape as a SQL Lab topic, so Slate lists it there with no app change. er.css travels inside the markup.
async function erLab(order) {
  const entry = `
    import { renderToStaticMarkup } from 'react-dom/server'
    import data from '${IQ}/src/data/er/er_uml.js'
    import ErViz, { ErDiagram, ErLines, UmlDiagram, UmlKinds, UmlRules } from '${IQ}/src/components/er/ErViz.jsx'
    import { uidFor } from '${IQ}/src/lib/qid.js'
    const PH = ['concept', 'rewrite', 'outer', 'inner', 'row']   // ErMode.jsx ROAD_PH
    // data-hl-block keys are the web's (ErMode.jsx).
    const Lesson = ({ l }) => (
      <article className="sl-lesson" data-lesson={l.id} data-hl-root={uidFor('sql', data.topic + ' / ' + l.id)}>
        <div className="sl-meta"><span className="sl-concept">{l.concept}</span></div>
        <h1 className="sl-title">{l.title}</h1>
        <div className="sl-question"><div className="sl-q-head"><span className="sl-q-label">Question</span></div><p data-hl-block="question">{l.question}</p></div>
        <div className="er-pattern"><p><b>শেখার জিনিস:</b> {l.pattern.learn}</p><p><b>একই ছাঁচ:</b> {l.pattern.same}</p></div>
        <div className="sl-vers">{['ধাপে ধাপে', 'ERD', 'UML'].map((t, i) => <div key={t} role="tab" className={'sl-ver' + (i ? '' : ' is-on')} data-v={i}><span className="sl-ver-label">{t}</span></div>)}</div>
        <div className="sl-version" data-v="0">
        <div className="er-road" style={{ position: 'static' }}>{data.roadmap.map((r, i) => (
          <div key={r.id} className={'er-road-i sl-ph-' + PH[i]}><b>{i + 1}. {r.label}</b><span>{r.job}</span></div>
        ))}</div>
        <div className="sl-steps">{l.steps.map((s, i) => (
          <section key={i} className={'sl-step sl-ph-' + PH[s.road - 1]}>
            <div className="sl-step-rail"><span className="sl-step-num">{i + 1}</span></div>
            <div className="sl-step-body">
              <div className="sl-step-head"><span className="sl-phase">{s.road}. {data.roadmap[s.road - 1].label}</span><h3 className="sl-step-title">{s.label}</h3></div>
              <ul className="sl-notes">{s.notes.map((t, j) => <li key={j}><span data-hl-block={'s' + (i + 1) + '.note' + j}>{t}</span></li>)}</ul>
              <ErViz viz={s.viz} diagram={l.diagram} />
            </div>
          </section>
        ))}</div>
        </div>
        <div className="sl-version" data-v="1" hidden>
        <section className="sl-answer"><h2>E-R diagram</h2><ErDiagram d={l.diagram} still />{l.answer.map(a => <ErLines key={a.title} {...a} />)}</section>
        <section className="sl-trap"><h2>Exam trap</h2><ul>{l.trap.map((t, i) => <li key={i}><span data-hl-block={'trap' + i}>{t}</span></li>)}</ul></section>
        </div>
        <div className="sl-version" data-v="2" hidden>
        <section className="sl-answer"><h2>UML class diagram</h2><UmlDiagram d={l.diagram} /><UmlKinds kinds={data.umlKinds} tip={data.umlKindsTip} d={l.diagram} /><UmlRules rules={data.umlRules} notes={l.umlNotes} /></section>
        </div>
      </article>
    )
    export const topic = data
    export const html = Object.fromEntries(data.lessons.map(l => [l.id, renderToStaticMarkup(<Lesson l={l} />)]))
  `
  const { topic, html } = await run(entry, IQ, [])
  const style = `<style>${fs.readFileSync(`${IQ}/src/components/er/er.css`, 'utf8')}</style>`
  rows.ict.push({
    kind: 'web', key: `sql_${topic.topic}`, sort_order: order,
    payload: {
      id: topic.topic, name: topic.name, sections: topic.sections,
      lessons: topic.lessons.map((l, i) => ({ id: l.id, kind: 'query', section: l.section, title: l.title, concept: l.concept, n: i + 1, versions: 1 })),
      html: Object.fromEntries(Object.entries(html).map(([id, h]) => [id, style + h])),
    },
  })
  console.log(`er ${topic.topic}: ${topic.lessons.length} lesson(s)`)
}

/** Practice » Programming » Template: the web's player (trace.js) and css travel inside each page. */
async function progTemplates(order) {
  const entry = `
    import { renderToStaticMarkup } from 'react-dom/server'
    import data from '${IQ}/src/data/programming/templates.json'
    import { LANGS, codeHtml, traceHtml } from '${IQ}/src/components/programming/trace.js'
    import { uidFor } from '${IQ}/src/lib/qid.js'
    const PH = ['concept', 'outer', 'inner', 'row']   // ProgrammingMode.jsx
    // data-hl-block keys are the web's; a line that differs per language is there once per language.
    const Text = ({ k, t }) => typeof t === 'object'
      ? LANGS.map((g, v) => <span key={g} className="sl-version" data-v={v} hidden={v > 0} data-hl-block={g + ':' + k}>{t[g]}</span>)
      : <span data-hl-block={k}>{t}</span>
    const Lesson = ({ l }) => (
      <article className="sl-lesson tp-main" data-lesson={l.id} data-hl-root={uidFor('sql', data.topic + ' / ' + l.id)}>
        <div className="sl-meta"><span className="sl-concept">{l.concept}</span></div>
        <h1 className="sl-title">{l.title}</h1>
        <div className="sl-question"><div className="sl-q-head"><span className="sl-q-label">Question</span></div><p data-hl-block="question">{l.question}</p></div>
        <div className="er-pattern"><p><b>কখন লাগবে:</b> {l.signal}</p><p><b>একই ছাঁচ:</b> {l.same}</p></div>
        <div className="sl-steps-head"><h2>ধাপে ধাপে</h2><div className="tp-langs">{LANGS.map((g, i) => <div key={g} role="tab" className={'sl-ver' + (i ? '' : ' is-on')} data-v={i}>{g}</div>)}</div></div>
        <div className="sl-steps">{l.phases.map(([title, notes], i) => (
          <section key={i} className={'sl-step sl-ph-' + PH[i % PH.length]}>
            <div className="sl-step-rail"><span className="sl-step-num">{i + 1}</span></div>
            <div className="sl-step-body">
              <div className="sl-step-head"><h3 className="sl-step-title">{title}</h3></div>
              <ul className="sl-notes">{notes.map((t, j) => <li key={j}><Text k={'s' + (i + 1) + '.note' + j} t={t} /></li>)}</ul>
              <div dangerouslySetInnerHTML={{ __html: traceHtml(l, i + 1) }} />
            </div>
          </section>
        ))}</div>
        <section className="sl-answer"><h2>কেন এভাবে</h2><dl className="tp-why">{l.why.map(([q, a], i) => <div key={i}><dt>{q}</dt><dd><Text k={'why' + i} t={a} /></dd></div>)}</dl></section>
        <section className="sl-trap"><h2>সাবধান</h2><ul>{l.trap.map((t, i) => <li key={i}><Text k={'trap' + i} t={t} /></li>)}</ul></section>
        <div className="sl-editor tp-ide">
          <div className="sl-editor-bar"><i className="sl-dot" /><i className="sl-dot" /><i className="sl-dot" />{['main.c', 'Main.java'].map((f, v) => <span key={f} className="sl-editor-name sl-version" data-v={v} hidden={v > 0}>{f}</span>)}</div>
          {LANGS.map((g, v) => <pre key={g} className="tr-code sl-version" data-v={v} hidden={v > 0} data-hl-block={g + ':code'} dangerouslySetInnerHTML={{ __html: codeHtml(l.full[g]) }} />)}
        </div>
        <div className="tp-block"><b>এই template যে program-এ আছে</b><div className="tp-uses">{l.uses.map(([id, name]) => <span key={id}>{name}</span>)}</div></div>
      </article>
    )
    export const topic = data
    export const html = Object.fromEntries(data.lessons.map(l => [l.id, renderToStaticMarkup(<Lesson l={l} />)]))
  `
  const { topic, html } = await run(entry, IQ, [])
  const src = f => fs.readFileSync(`${IQ}/src/components/${f}`, 'utf8')
  const style = `<style>${src('er/er.css')}${src('programming/template.css')}</style>`
  const script = `<script>(function(){${src('programming/trace.js').replace(/^export /gm, '')}\ninstallTrace(document)})()</script>`
  rows.ict.push({
    kind: 'web', key: topic.topic, sort_order: order,
    payload: {
      id: topic.topic, name: topic.name, sections: topic.sections,
      lessons: topic.lessons.map((l) => ({ id: l.id, kind: 'query', section: l.section, title: l.title, concept: l.concept, n: l.n, versions: 1 })),
      html: Object.fromEntries(Object.entries(html).map(([id, h]) => [id, style + h + script])),
    },
  })
  console.log(`templates: ${topic.lessons.length} lesson(s)`)
}

/** Reads KEY=value pairs from a web project's env files. */
function envOf(project) {
  const env = {}
  for (const f of ['.env', '.env.local']) {
    if (!fs.existsSync(`${project}/${f}`)) continue
    for (const line of fs.readFileSync(`${project}/${f}`, 'utf8').split('\n')) {
      const m = line.match(/^\s*([\w.]+)\s*=\s*(.*)\s*$/)
      if (m && !line.trimStart().startsWith('#')) env[m[1]] = m[2].trim().replace(/^["']|["']$/g, '')
    }
  }
  return env
}

/** Upserts a project's rows into its own Supabase project (service role key from that project's env). */
async function publish(name, project) {
  const list = rows[name]
  for (const r of list) console.log(`  ${name}/${r.kind}/${r.key}: ${(JSON.stringify(r.payload).length / 1024).toFixed(0)} KB`)
  if (DRY) return console.log(`${name}: dry run, nothing uploaded`)
  const env = envOf(project)
  if (!env.VITE_SUPABASE_URL || !env.SUPABASE_SERVICE_ROLE_KEY) throw new Error(`${project}: missing VITE_SUPABASE_URL / SUPABASE_SERVICE_ROLE_KEY`)
  const { createClient } = createRequire(`${project}/package.json`)('@supabase/supabase-js')
  const db = createClient(env.VITE_SUPABASE_URL, env.SUPABASE_SERVICE_ROLE_KEY)
  for (const r of list) { // one at a time: the math page alone is ~600 KB
    const { error } = await db.from('content_blobs').upsert({ ...r, updated_at: new Date().toISOString() }, { onConflict: 'kind,key' })
    if (error) throw new Error(`${name}/${r.key}: ${error.message}`)
  }
  console.log(`${name}: published ${list.length} rows`)
}

// ── Highlights inside the equation WebView: the web's own anchoring + painting code, plus glue ──
function highlightScript() {
  const strip = (t) => t.replace(/^export /gm, '').replace(/^import .*$/gm, '')
  const anchor = strip(fs.readFileSync(`${GQ}/src/lib/textAnchor.js`, 'utf8'))
  const dom = strip(fs.readFileSync(`${GQ}/src/lib/highlightDom.js`, 'utf8')).replace(/DEFAULT_COLOR/g, "'mint'")
  const glue = fs.readFileSync(new URL('./highlight-glue.js', import.meta.url), 'utf8')
  fs.writeFileSync(`${OUT}/web/highlight.js`, `/* Generated by tools/prerender/build.mjs from the web apps' textAnchor.js and highlightDom.js. */\n(function(){\n${anchor}\n${dom}\n${glue}\n})();\n`)
  console.log('highlight.js written')
}

// ── KaTeX css + fonts (woff2 only: every WebView that runs this app supports it) ──
function katex() {
  const dist = `${GQ}/node_modules/katex/dist`
  fs.mkdirSync(`${OUT}/web/katex/fonts`, { recursive: true })
  let css = fs.readFileSync(`${dist}/katex.min.css`, 'utf8')
  css = css.replace(/,url\([^)]*\.woff\) format\("woff"\)/g, '').replace(/,url\([^)]*\.ttf\) format\("truetype"\)/g, '')
  fs.writeFileSync(`${OUT}/web/katex/katex.min.css`, css)
  for (const f of fs.readdirSync(`${dist}/fonts`).filter((f) => f.endsWith('.woff2'))) fs.copyFileSync(`${dist}/fonts/${f}`, `${OUT}/web/katex/fonts/${f}`)
  for (const [name, file] of [['equation', `${IQ}/src/components/equation/equation.css`], ['mathformulas', `${GQ}/src/components/utility/MathFormulas.css`], ['sql', `${IQ}/src/components/sql/sql.css`]]) {
    // Slate's copies are adapted (e.g. equation diagrams fill the card), so an existing one is never overwritten.
    if (!fs.existsSync(`${OUT}/web/${name}.css`)) fs.copyFileSync(file, `${OUT}/web/${name}.css`)
  }
  console.log('katex css + fonts copied')
}

try {
  // --only=sql: just the SQL lessons; --only=er: just ER & UML; --only=prog: just the program templates.
  const only = process.argv.find(a => a.startsWith('--only='))?.slice(7)
  if (!only) { await math(); await english(); await equations(); katex(); highlightScript() }
  if (!only || only === 'sql') { await sqlLab('subquery', 0); await sqlLab('core', 1) }
  if (!only || only === 'er') await erLab(2)
  if (!only || only === 'prog') await progTemplates(3)
  await publish('general', GQ); await publish('ict', IQ)
} finally { fs.rmSync(TMP, { recursive: true, force: true }) }
