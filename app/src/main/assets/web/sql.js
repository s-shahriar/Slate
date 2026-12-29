/* SQL Lab lesson: the V1 / V2 tabs show one version block (query, steps, output) and hide the others.
   Each tab has a star: tapping it marks that version as preferred (Slate saves it as user_progress.preferred, the same
   column the web uses); tapping the filled star clears it. The page opens on the preferred version, and a preference
   that arrives later (sync) switches to it only while the user hasn't picked a tab. */
(function () {
  var init = window.__init || {};
  var pref = init.preferred == null ? null : init.preferred;
  var touched = false;

  function show(v) {
    var btns = document.querySelectorAll('.sl-ver');
    for (var i = 0; i < btns.length; i++) {
      var on = btns[i].getAttribute('data-v') === String(v);
      btns[i].classList.toggle('is-on', on);
      btns[i].setAttribute('aria-selected', on ? 'true' : 'false');
    }
    var blocks = document.querySelectorAll('.sl-version');
    for (var j = 0; j < blocks.length; j++) blocks[j].hidden = blocks[j].getAttribute('data-v') !== String(v);
    if (window.recoverQuery) window.recoverQuery();   // a switched version starts covered again
  }

  function paint() {
    var btns = document.querySelectorAll('.sl-ver');
    for (var i = 0; i < btns.length; i++) {
      var on = pref != null && btns[i].getAttribute('data-v') === String(pref);
      btns[i].classList.toggle('is-pref', on);
      var star = btns[i].querySelector('.sl-pref');
      if (star) star.setAttribute('aria-pressed', on ? 'true' : 'false');
    }
  }

  window.setPreferred = function (v) {
    pref = v == null ? null : v;
    paint();
    if (!touched && pref != null && document.querySelector('.sl-ver[data-v="' + pref + '"]')) show(pref);
  };

  document.addEventListener('click', function (ev) {
    var star = ev.target.closest('.sl-pref');
    if (star) {
      ev.stopPropagation();
      touched = true;
      var v = parseInt(star.closest('.sl-ver').getAttribute('data-v'), 10);
      pref = pref === v ? null : v;
      paint();
      if (window.Slate && window.Slate.prefer) window.Slate.prefer(pref == null ? -1 : pref);
      return;
    }
    var b = ev.target.closest('.sl-ver');
    if (!b) return;
    touched = true;
    show(b.getAttribute('data-v'));
  });

  function start() {
    paint();
    if (pref != null && document.querySelector('.sl-ver[data-v="' + pref + '"]')) show(pref);
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();

/* Tap a step picture and it opens full screen: drag to move it, pinch or the − + Fit buttons to resize it; the ✕, Back or a
   tap on the empty area closes it. A tap that ends a text selection does nothing. The panZoom block is copied word for word
   from ict-quiz src/components/sql/vizZoom.js. */
(function () {
/* panZoom:start */
// Opens `svg` full screen inside `host`; returns the function that closes it. onClose runs once, however it closes.
function panZoom(svg, host, tapX, tapY, onClose) {
  const START = 1.25, EDGE = 80, STEP = 1.3
  const vb = svg.viewBox && svg.viewBox.baseVal
  const W = (vb && vb.width) || svg.clientWidth, H = (vb && vb.height) || svg.clientHeight
  const layer = document.createElement('div')
  layer.className = 'sl-zoom'
  layer.setAttribute('role', 'dialog')
  const icon = d => '<svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="' + d + '"/></svg>'
  layer.innerHTML = '<button type="button" class="sl-zoom-x" aria-label="Close">' + icon('M6 6l12 12M18 6L6 18') + '</button>' +
    '<div class="sl-zoom-pane"></div>' +
    '<div class="sl-zoom-bar"><button type="button" data-z="out" aria-label="ছোট করো">' + icon('M5 12h14') + '</button>' +
    '<button type="button" data-z="fit" aria-label="পুরোটা দেখাও">Fit</button>' +
    '<button type="button" data-z="in" aria-label="বড় করো">' + icon('M5 12h14M12 5v14') + '</button></div>'
  const pane = layer.querySelector('.sl-zoom-pane')
  const copy = svg.cloneNode(true)
  copy.removeAttribute('style')
  pane.appendChild(copy)
  host.appendChild(layer)

  let k = 1, x = 0, y = 0
  const vw = () => pane.clientWidth, vh = () => pane.clientHeight
  // The whole picture, clear of the ✕ above and the buttons below.
  const fitK = () => Math.max(0.05, Math.min((vw() - 24) / W, (vh() - 136) / H))
  const clamp = (v, lo, hi) => Math.min(Math.max(v, lo), hi)
  // The width is set rather than a CSS scale, so lines and text stay sharp at every size.
  const paint = () => {
    x = clamp(x, EDGE - W * k, vw() - EDGE)
    y = clamp(y, EDGE - H * k, vh() - EDGE)
    copy.style.cssText = 'width:' + W * k + 'px;height:' + H * k + 'px;transform:translate(' + x + 'px,' + y + 'px)'
  }
  const centre = () => { x = (vw() - W * k) / 2; y = (vh() - H * k) / 2 }
  // Resize keeping the point (px, py) of the pane where it is.
  const zoomTo = (next, px, py) => {
    const f = fitK(), n = clamp(next, Math.min(f, 1) / 2, Math.max(f, 1) * 6)
    x = px - (px - x) * n / k
    y = py - (py - y) * n / k
    k = n
    paint()
  }
  const zoomMid = f => zoomTo(k * f, vw() / 2, vh() / 2)
  const fit = () => { k = fitK(); centre(); paint() }

  // Open at a readable size; when that is bigger than the screen, start at the part that was tapped.
  k = Math.max(fitK(), START)
  centre()
  if (W * k > vw() - 24) x = clamp(vw() / 2 - tapX * W * k, vw() - 12 - W * k, 12)
  if (H * k > vh() - 136) y = clamp(vh() / 2 - tapY * H * k, vh() - 72 - H * k, 64)
  paint()

  // One finger or the mouse drags, two fingers pinch. `moved` keeps the click that ends a drag from closing the layer.
  const at = new Map()
  let moved = false, sx = 0, sy = 0
  const local = e => { const r = pane.getBoundingClientRect(); return [e.clientX - r.left, e.clientY - r.top] }
  const pinch = () => { const [a, b] = [...at.values()]; return { d: Math.hypot(a[0] - b[0], a[1] - b[1]) || 1, x: (a[0] + b[0]) / 2, y: (a[1] + b[1]) / 2 } }
  pane.addEventListener('pointerdown', e => {
    if (e.pointerType === 'mouse' && e.button !== 0) return
    if (!at.size) { moved = false; [sx, sy] = local(e) }
    if (at.size < 2) at.set(e.pointerId, local(e))
  })
  pane.addEventListener('pointermove', e => {
    if (!at.has(e.pointerId)) return
    if (e.pointerType === 'mouse' && !e.buttons) return up(e) // released outside the window
    const p = local(e), was = at.get(e.pointerId)
    if (at.size === 2) {
      const a = pinch()
      at.set(e.pointerId, p)
      const b = pinch()
      moved = true
      x += b.x - a.x; y += b.y - a.y
      zoomTo(k * b.d / a.d, b.x, b.y)
      return
    }
    if (!moved) {
      if (Math.hypot(p[0] - sx, p[1] - sy) < 6) return
      moved = true
      layer.classList.add('is-grabbing')
      try { pane.setPointerCapture(e.pointerId) } catch { /* still drags inside the pane */ }
    }
    at.set(e.pointerId, p)
    x += p[0] - was[0]; y += p[1] - was[1]
    paint()
  })
  const up = e => { at.delete(e.pointerId); if (!at.size) layer.classList.remove('is-grabbing') }
  pane.addEventListener('pointerup', up)
  pane.addEventListener('pointercancel', up)
  layer.addEventListener('wheel', e => {
    e.preventDefault()
    const [px, py] = local(e)
    const dy = e.deltaY * (e.deltaMode === 1 ? 33 : 1) // Firefox counts in lines
    zoomTo(k * Math.exp(-clamp(dy, -120, 120) * (e.ctrlKey ? 0.01 : 0.002)), px, py)
  }, { passive: false })

  const onKey = e => {
    if (e.key === 'Escape') return close()
    if (e.ctrlKey || e.metaKey || e.altKey) return
    const pan = { ArrowLeft: [60, 0], ArrowRight: [-60, 0], ArrowUp: [0, 60], ArrowDown: [0, -60] }[e.key]
    if (pan) { x += pan[0]; y += pan[1]; paint() }
    else if (e.key === '+' || e.key === '=') zoomMid(STEP)
    else if (e.key === '-') zoomMid(1 / STEP)
    else if (e.key === '0') fit()
    else return
    e.preventDefault()
  }
  let open = true
  const close = () => {
    if (!open) return
    open = false
    layer.remove()
    document.removeEventListener('keydown', onKey)
    window.removeEventListener('resize', paint)
    onClose()
  }
  // Chrome swallows the click of the first tap after a quick flick, so for touch the buttons act on the release itself.
  const press = b => (b.dataset.z === 'fit' ? fit() : zoomMid(b.dataset.z === 'in' ? STEP : 1 / STEP))
  let released = 0
  layer.addEventListener('pointerup', e => {
    if (e.pointerType === 'mouse' || !(e.target instanceof Element)) return
    const b = e.target.closest('[data-z]')
    if (b) { released = Date.now(); press(b) }
    // Closing waits for the click, which would otherwise land on the page underneath.
    else if (e.target.closest('.sl-zoom-x')) setTimeout(close, 300)
  })
  layer.addEventListener('click', e => {
    e.stopPropagation()
    const b = e.target.closest('[data-z]')
    if (b) return Date.now() - released > 500 && press(b)
    if (e.target.closest('.sl-zoom-x')) return close()
    if (!moved && e.target === pane) close()
  })
  document.addEventListener('keydown', onKey)
  window.addEventListener('resize', paint)
  return close
}
/* panZoom:end */

  let close = null
  const tell = v => { if (window.Slate && window.Slate.zoomed) window.Slate.zoomed(v) }
  document.addEventListener('click', ev => {
    const svg = ev.target.closest && ev.target.closest('.sl-viz')
    if (!svg || close) return
    if (String(window.getSelection ? window.getSelection() : '').trim()) return
    const r = svg.getBoundingClientRect()
    close = panZoom(svg, document.querySelector('.sl-root') || document.body, (ev.clientX - r.left) / (r.width || 1), (ev.clientY - r.top) / (r.height || 1), () => { close = null; tell(false) })
    tell(true)
  })
  window.closeVizZoom = () => { if (!close) return false; close(); return true }
})();

/* Eye mode on the query panel only (port of ict-quiz SqlMode.jsx QueryPanel — keep them in step): the query is blurred
   one logical step at a time; a tap opens that step, "পরের ধাপ" walks them in the order the answer is worked out. Starts off
   on every lesson; a switched version starts covered again. */
(function () {
  var on = false;
  var ICON = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">';
  var EYE = ICON + '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/></svg>';
  var EYE_OFF = ICON + '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/><path d="M3 3l18 18"/></svg>';
  var AGAIN = ICON + '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg>';

  // Copy of ict-quiz src/lib/sqlOrder.js (the rules are explained there).
  function sqlRunSteps(query) {
    const RANK = { FROM: 0, WHERE: 1, GROUP: 2, SELECT: 3, HAVING: 4, ORDER: 5, LIMIT: 6 }
    const JOINS = /^(LEFT|RIGHT|INNER|CROSS|FULL|OUTER|JOIN)$/
    const toks = []
    String(query).split('\n').forEach((row, line) => {
      for (const m of row.matchAll(/--.*$|'[^']*'|\w+|[^\s\w]/g)) toks.push({ t: m[0], u: m[0].toUpperCase(), line, a: m.index, b: m.index + m[0].length })
    })
    const code = toks.filter(k => !k.t.startsWith('--'))
    // UPDATE, DELETE, CREATE, and two SELECTs joined by UNION / INTERSECT / EXCEPT: one step per line, top to bottom.
    if (code[0]?.u !== 'SELECT' || code.some(k => /^(UNION|INTERSECT|EXCEPT|MINUS)$/.test(k.u))) {
      return [...new Set(toks.map(k => k.line))].map(l => { const r = toks.filter(k => k.line === l); return [[l, r[0].a, r[r.length - 1].b]] });
    }
    let at = 0
    // One SELECT block: its clauses, each cut into parts (every JOIN after the first is a part of its own).
    const block = isSub => {
      const from = at, clauses = []
      let depth = 0, part = null, joins = 0
      if (isSub) at++ // its "("
      while (at < code.length) {
        const k = code[at]
        if (k.t === ')' && depth === 0) { if (isSub) { part.toks.push(k); at++ } break }
        if (k.t === '(' && code[at + 1]?.u === 'SELECT') { part.subs.push(block(true)); continue }
        if (depth === 0 && k.u in RANK) {
          clauses.push({ rank: RANK[k.u], parts: [part = { toks: [], subs: [] }] })
          joins = 0
          if (isSub && clauses.length === 1) part.toks.push(code[from])
        } else if (depth === 0 && JOINS.test(k.u) && !JOINS.test(code[at - 1].u) && joins++ > 0) {
          clauses[clauses.length - 1].parts.push(part = { toks: [], subs: [] })
        }
        part.toks.push(k)
        if (k.t === '(') depth++
        if (k.t === ')') depth--
        at++
      }
      const all = code.slice(from, at), known = new Set()
      all.forEach((k, i) => {
        if (k.u !== 'FROM' && k.u !== 'JOIN' && k.u !== 'AS') return
        if (all[i + 1]) known.add(all[i + 1].t)
        if (k.u !== 'AS' && all[i + 2]) known.add(all[i + 2].t)
      })
      return {
        parts: clauses.sort((x, y) => x.rank - y.rank).flatMap(c => c.parts),
        // Correlated: it uses a table name that it does not define itself.
        correlated: all.some((k, i) => all[i + 1]?.t === '.' && !known.has(k.t)),
        oneLine: isSub && all.every(k => k.line === all[0].line),
      }
    }
    const steps = []
    const walk = b => {
      b.parts.forEach(p => p.subs.forEach(s => { if (!s.correlated) walk(s) }))
      if (b.oneLine) {
        b.parts.forEach(p => p.subs.forEach(s => { if (s.correlated) walk(s) }))
        steps.push(b.parts.flatMap(p => p.toks))
      } else b.parts.forEach(p => { p.subs.forEach(s => { if (s.correlated) walk(s) }); steps.push(p.toks) })
    }
    walk(block(false))
    const stepOf = new Map()
    steps.forEach((s, n) => s.forEach(k => stepOf.set(k, n)))
    // Neighbouring tokens of one step on one line become one piece; a comment goes with the code before it.
    const out = steps.map(() => [])
    let prev = null, n = 0
    toks.forEach(k => {
      const own = stepOf.has(k) ? stepOf.get(k) : n
      if (prev && own === n && prev[0] === k.line) prev[2] = k.b
      else out[own].push(prev = [k.line, k.a, k.b])
      n = own
    })
    return out
  }

  // Wraps every step's part of each line in <span class="sl-cv-piece" data-step>, splitting text nodes where steps meet.
  function cut(ed) {
    var cells = ed.querySelectorAll('.sl-line .sl-lc');
    var steps = sqlRunSteps([].map.call(cells, function (c) { return c.textContent; }).join('\n'));
    ed.cvCount = steps.length;
    steps.forEach(function (s, n) {
      s.forEach(function (p) {
        var walker = document.createTreeWalker(cells[p[0]], NodeFilter.SHOW_TEXT), nodes = [], at = 0, node;
        while ((node = walker.nextNode())) { nodes.push([node, at]); at += node.length; }
        nodes.forEach(function (x) {
          var a = Math.max(p[1] - x[1], 0), b = Math.min(p[2] - x[1], x[0].length);
          if (a >= b) return;
          var r = document.createRange(), span = document.createElement('span');
          r.setStart(x[0], a); r.setEnd(x[0], b);
          span.className = 'sl-cv-piece'; span.setAttribute('data-step', n);
          r.surroundContents(span);
        });
      });
    });
  }
  function paint(ed) {
    [].forEach.call(ed.querySelectorAll('.sl-cv-piece'), function (s) { s.classList.toggle('sl-cv-hidden', on && !ed.cvOpen[s.getAttribute('data-step')]); });
    var total = ed.cvCount, open = Object.keys(ed.cvOpen).length;
    ed.classList.toggle('is-covering', on);
    var eye = ed.querySelector('.sl-eye');
    eye.innerHTML = on ? EYE : EYE_OFF;
    eye.setAttribute('aria-pressed', on ? 'true' : 'false');
    ed.querySelector('.sl-cv-count').textContent = open + '/' + total;
    ed.querySelector('.sl-cv-next').disabled = ed.querySelector('.sl-cv-all').disabled = open === total;
    ed.querySelector('.sl-cv-again').disabled = open === 0;
  }
  function reset(ed) { ed.cvOpen = {}; paint(ed); }
  function each(f) { [].forEach.call(document.querySelectorAll('.sl-editor'), f); }
  window.recoverQuery = function () { if (on) each(function (ed) { if (ed.cvOpen) reset(ed); }); };

  document.addEventListener('click', function (ev) {
    var ed = ev.target.closest && ev.target.closest('.sl-editor');
    if (!ed || !ed.cvOpen) return;
    if (ev.target.closest('.sl-eye')) { on = !on; each(reset); return; }
    if (ev.target.closest('.sl-cv-again')) return reset(ed);
    var n = 0, piece = ev.target.closest('.sl-cv-hidden');
    if (ev.target.closest('.sl-cv-all')) for (; n < ed.cvCount; n++) ed.cvOpen[n] = 1;
    else if (ev.target.closest('.sl-cv-next')) { while (ed.cvOpen[n]) n++; ed.cvOpen[n] = 1; }
    else if (piece) ed.cvOpen[piece.getAttribute('data-step')] = 1;
    else return;
    paint(ed);
  });

  function start() {
    each(function (ed) {
      var bar = ed.querySelector('.sl-editor-bar');
      if (!bar || bar.querySelector('.sl-eye')) return;
      bar.insertAdjacentHTML('beforeend',
        '<span class="sl-cv-count"></span><button type="button" class="sl-cv sl-cv-next">পরের ধাপ ›</button>' +
        '<button type="button" class="sl-cv sl-cv-all">সব</button>' +
        '<button type="button" class="sl-cv sl-cv-again" aria-label="আবার ঢাকো">' + AGAIN + '</button>' +
        '<button type="button" class="sl-eye" aria-label="Query ঢাকো / দেখাও"></button>');
      cut(ed);
      reset(ed);
    });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
