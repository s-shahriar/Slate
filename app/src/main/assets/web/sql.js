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

/* Tap a step picture and it opens full screen at 1.25× its natural size, pannable; any tap there (or the ✕) closes it.
   A tap that ends a text selection does nothing. Port of ict-quiz src/components/sql/vizZoom.js — keep them in step. */
(function () {
  var SCALE = 1.25;
  var open = null;
  function tell(v) { if (window.Slate && window.Slate.zoomed) window.Slate.zoomed(v); }
  function close() { if (open) { open.parentNode.removeChild(open); open = null; tell(false); } }
  document.addEventListener('click', function (ev) {
    if (open) return;
    var svg = ev.target.closest && ev.target.closest('.sl-viz');
    if (!svg) return;
    if (String(window.getSelection ? window.getSelection() : '').trim()) return;
    var vb = svg.viewBox && svg.viewBox.baseVal;
    var copy = svg.cloneNode(true);
    var w = Math.max(Math.round(((vb && vb.width) || svg.clientWidth) * SCALE), window.innerWidth - 24);
    copy.removeAttribute('style');
    copy.style.width = w + 'px';
    copy.style.maxWidth = 'none';
    var layer = document.createElement('div');
    layer.className = 'sl-zoom';
    layer.innerHTML = '<button class="sl-zoom-x" aria-label="Close"><svg viewBox="0 0 24 24" width="22" height="22" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"><path d="M6 6l12 12M18 6L6 18"/></svg></button>';
    var pane = document.createElement('div');
    pane.className = 'sl-zoom-pane';
    pane.appendChild(copy);
    layer.appendChild(pane);
    layer.addEventListener('click', function (e) { e.stopPropagation(); close(); });
    (document.querySelector('.sl-root') || document.body).appendChild(layer);
    open = layer;
    tell(true);
    var r = svg.getBoundingClientRect();
    var fx = r.width ? (ev.clientX - r.left) / r.width : 0.5;
    pane.scrollLeft = Math.max(0, fx * pane.scrollWidth - pane.clientWidth / 2);
  });
  window.closeVizZoom = function () { if (!open) return false; close(); return true; };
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
