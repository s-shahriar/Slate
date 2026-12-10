/* Drives a pre-rendered formula page. Everything is rendered "covered" once; this switches cover mode on and off,
   reveals one covered element per tap, and talks to Slate (stars, current section). */
(function () {
  var init = window.__init || {};
  var cover = !!init.cover;
  var covers = [];

  function collect() {
    var els = document.querySelectorAll('.mf-covered,.mf-tex-covered,.eq-covered');
    for (var i = 0; i < els.length; i++) {
      var e = els[i];
      var cls = e.classList.contains('mf-covered') ? 'mf-covered' : e.classList.contains('mf-tex-covered') ? 'mf-tex-covered' : 'eq-covered';
      e.setAttribute('data-cv', cls);
      covers.push(e);
    }
  }

  // A diagram is too wide for the card at a readable size: tapping it opens a full-screen copy at a larger size that can be
  // panned in both directions; tapping the dimmed edge or the close button returns to the page.
  function openDiagram(svg) {
    var box = document.createElement('div');
    box.className = 'eq-zoom';
    var scroller = document.createElement('div');
    scroller.className = 'eq-zoom-scroll';
    var big = svg.cloneNode(true);
    big.removeAttribute('width'); big.removeAttribute('height');
    scroller.appendChild(big);
    var close = document.createElement('button');
    close.className = 'eq-zoom-close'; close.textContent = '✕'; close.setAttribute('aria-label', 'Close');
    box.appendChild(scroller); box.appendChild(close);
    box.addEventListener('click', function (ev) { if (ev.target === box || ev.target === close || ev.target === scroller) box.remove(); });
    // Inside .eq-page: the diagram's colours (--eq-*) are defined there.
    (document.querySelector('.eq-page') || document.body).appendChild(box);
  }

  window.setCover = function (on) {
    cover = !!on;
    var wrap = document.querySelector('.mf-wrap');
    if (wrap) wrap.classList.toggle('mf-cover-on', cover);
    var shown = document.querySelectorAll('.mf-revealed');
    for (var i = 0; i < shown.length; i++) shown[i].classList.remove('mf-revealed');
    for (var j = 0; j < covers.length; j++) covers[j].classList.toggle(covers[j].getAttribute('data-cv'), cover);
  };

  window.setImportant = function (uids) {
    var set = {};
    for (var i = 0; i < uids.length; i++) set[uids[i]] = 1;
    // Math: a star on each card. Equations: a star in each group's header.
    var cards = document.querySelectorAll('.mf-card[data-uid], .eq-group[data-uid]');
    for (var j = 0; j < cards.length; j++) {
      var c = cards[j], on = !!set[c.getAttribute('data-uid')];
      c.classList.toggle('is-important', on);
      var b = c.querySelector(':scope > .mf-imp-btn, :scope > .eq-group-head > .eq-imp-btn');
      if (b) { b.classList.toggle('on', on); b.setAttribute('aria-pressed', on ? 'true' : 'false'); }
    }
    // One formula on its own: equation rows, table rows, math formula boxes. Its star sits inside the row.
    var rows = document.querySelectorAll('[data-row-uid]');
    for (var k = 0; k < rows.length; k++) {
      var r = rows[k], ron = !!set[r.getAttribute('data-row-uid')];
      r.classList.toggle('is-important', ron);
      var rb = r.querySelector('.eq-row-imp, .mf-row-imp');
      if (rb) { rb.classList.toggle('on', ron); rb.setAttribute('aria-pressed', ron ? 'true' : 'false'); }
    }
    // A table section's heading stays with its starred rows in Important-only.
    var heads = document.querySelectorAll('tr[data-sec-head]');
    for (var h = 0; h < heads.length; h++) {
      var hd = heads[h], tb = hd.closest('table'), name = hd.getAttribute('data-sec-head'), any = false;
      var mine = tb ? tb.querySelectorAll('tr[data-sec].is-important') : [];
      for (var q = 0; q < mine.length; q++) if (mine[q].getAttribute('data-sec') === name) { any = true; break; }
      hd.classList.toggle('sec-on', any);
    }
  };

  window.setImportantOnly = function (on) {
    var r = document.querySelector('.mf-root');
    if (r) r.classList.toggle('mf-important-only', !!on);
    var e = document.querySelector('.eq-page');
    if (e) e.classList.toggle('eq-important-only', !!on);
  };

  window.scrollToId = function (id) {
    var el = document.getElementById(id);
    if (el) el.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  document.addEventListener('click', function (e) {
    var t = e.target;
    if (!t || !t.closest) return;
    var rowStar = t.closest('.eq-row-imp, .mf-row-imp');
    if (rowStar) {
      var row = rowStar.closest('[data-row-uid]');
      var ruid = row && row.getAttribute('data-row-uid');
      if (ruid && window.Slate) window.Slate.toggleImportant(ruid);
      e.preventDefault(); e.stopPropagation();
      return;
    }
    var star = t.closest('.mf-imp-btn, .eq-imp-btn');
    if (star) {
      var card = star.closest('.mf-card, .eq-group');
      var uid = card && card.getAttribute('data-uid');
      if (uid && window.Slate) window.Slate.toggleImportant(uid);
      e.preventDefault();
      return;
    }
    var fig = t.closest('.eq-diagram svg');
    if (fig) { openDiagram(fig); e.preventDefault(); return; }
    if (!cover) return;
    var cv = t.closest('[data-cv]');
    if (cv) { cv.classList.toggle(cv.getAttribute('data-cv')); return; }
    var st = t.closest('.mf-cmp-table:not(.mf-no-cover) td.hl, .mf-fi, .mf-set-box-val, .mf-cv');
    if (st) st.classList.toggle('mf-revealed');
  }, true);

  // The diagrams are drawn on a fixed canvas with generous blank margins (right for a desktop column). On a phone that
  // empty space is just wasted card width, so each one is cropped to its real content plus a small margin.
  function cropDiagrams() {
    var svgs = document.querySelectorAll('.eq-diagram svg');
    for (var i = 0; i < svgs.length; i++) {
      var svg = svgs[i];
      try {
        var b = svg.getBBox();
        if (!(b.width > 40 && b.height > 40)) continue;
        var pad = 8;
        svg.setAttribute('viewBox', (b.x - pad) + ' ' + (b.y - pad) + ' ' + (b.width + 2 * pad) + ' ' + (b.height + 2 * pad));
      } catch (e) { /* not laid out: keep the original canvas */ }
    }
  }

  function start() {
    cropDiagrams();
    collect();
    window.setCover(cover);
    window.setImportant(init.important || []);
    window.setImportantOnly(!!init.importantOnly);
    // Tell Slate which section is under the top of the page, so its chip row can follow.
    var secs = document.querySelectorAll('.mf-section, .eq-group');
    if ('IntersectionObserver' in window && window.Slate && window.Slate.onSection) {
      var obs = new IntersectionObserver(function (entries) {
        entries.forEach(function (en) { if (en.isIntersecting) window.Slate.onSection(en.target.id); });
      }, { rootMargin: '-10% 0px -75% 0px' });
      for (var i = 0; i < secs.length; i++) obs.observe(secs[i]);
    }
    if (window.Slate && window.Slate.onReady) window.Slate.onReady();
  }
  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start); else start();
})();
