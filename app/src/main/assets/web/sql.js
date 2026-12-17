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

/* Eye mode on the query panel only (port of ict-quiz SqlMode.jsx QueryPanel — keep them in step): every line of the query
   is blurred; a tap opens one line, "পরের লাইন" walks them in order. Starts off on every lesson; a switched version starts
   covered again. A line holding only brackets is the frame and stays visible. */
(function () {
  var on = false;
  var ICON = '<svg viewBox="0 0 24 24" width="15" height="15" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">';
  var EYE = ICON + '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/></svg>';
  var EYE_OFF = ICON + '<path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7-10-7-10-7z"/><circle cx="12" cy="12" r="3"/><path d="M3 3l18 18"/></svg>';
  var AGAIN = ICON + '<path d="M3 12a9 9 0 1 0 3-6.7L3 8"/><path d="M3 3v5h5"/></svg>';

  function lines(ed) {
    return [].filter.call(ed.querySelectorAll('.sl-line'), function (l) { return /[^\s();]/.test(l.querySelector('.sl-lc').textContent); });
  }
  function paint(ed) {
    var all = lines(ed), left = ed.querySelectorAll('.sl-line.is-hidden').length;
    ed.classList.toggle('is-covering', on);
    var eye = ed.querySelector('.sl-eye');
    eye.innerHTML = on ? EYE : EYE_OFF;
    eye.setAttribute('aria-pressed', on ? 'true' : 'false');
    ed.querySelector('.sl-cv-count').textContent = (all.length - left) + '/' + all.length;
    ed.querySelector('.sl-cv-next').disabled = ed.querySelector('.sl-cv-all').disabled = left === 0;
    ed.querySelector('.sl-cv-again').disabled = left === all.length;
  }
  function cover(ed, hide) {
    lines(ed).forEach(function (l) { l.classList.toggle('is-hidden', hide); });
    paint(ed);
  }
  function each(f) { [].forEach.call(document.querySelectorAll('.sl-editor'), f); }
  window.recoverQuery = function () { if (on) each(function (ed) { cover(ed, true); }); };

  document.addEventListener('click', function (ev) {
    var ed = ev.target.closest && ev.target.closest('.sl-editor');
    if (!ed) return;
    if (ev.target.closest('.sl-eye')) { on = !on; each(function (e) { cover(e, on); }); return; }
    if (ev.target.closest('.sl-cv-all')) return cover(ed, false);
    if (ev.target.closest('.sl-cv-again')) return cover(ed, true);
    var line = ev.target.closest('.sl-cv-next') ? ed.querySelector('.sl-line.is-hidden') : ev.target.closest('.sl-line.is-hidden');
    if (line) { line.classList.remove('is-hidden'); paint(ed); }
  });

  function start() {
    each(function (ed) {
      var bar = ed.querySelector('.sl-editor-bar');
      if (!bar || bar.querySelector('.sl-eye')) return;
      bar.insertAdjacentHTML('beforeend',
        '<span class="sl-cv-count"></span><button type="button" class="sl-cv sl-cv-next">পরের লাইন ›</button>' +
        '<button type="button" class="sl-cv sl-cv-all">সব</button>' +
        '<button type="button" class="sl-cv sl-cv-again" aria-label="আবার ঢাকো">' + AGAIN + '</button>' +
        '<button type="button" class="sl-eye" aria-label="Query ঢাকো / দেখাও"></button>');
      paint(ed);
    });
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
