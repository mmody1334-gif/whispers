// GET /api/search?q=...
// Unified search: Rawy (AR) + IslamHouse (AR) + GoldenAudiobooks + LibriVox + Internet Archive + Podcasts (Fyyd/iTunes) + Open Library (cover enrichment).
import {
  json, err, norm, normAr, extractSeriesIndex, arWordHits, coverLookup, asirCover,
  gaSearch, splitGaTitle, lvSearch, olSearch, iaSearch, iaSearchPhrase,
  podSearch, rawySearch, ihSearch,
} from './_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, OPTIONS', 'Access-Control-Allow-Headers': 'Range, Content-Type' } });
}

function pushSource(e, srcObj) {
  if (!srcObj || !srcObj.src || !srcObj.id) return;
  if (!e.sources.some((s) => s.src === srcObj.src && s.id === srcObj.id)) {
    e.sources.push(srcObj);
  }
}

export async function onRequestGet({ request }) {
  const url = new URL(request.url);
  const q = (url.searchParams.get('q') || '').trim();
  if (q.length < 2) return err('query too short', 400);

  const arabic = /[\u0600-\u06FF]/.test(q);
  const podSearches = arabic
    ? Promise.allSettled([podSearch(q, { country: 'EG' }), podSearch(q, { country: 'SA' })])
        .then((rs) => {
          const seen = new Set();
          const out = [];
          for (const r of rs) {
            if (r.status !== 'fulfilled') continue;
            for (const p of r.value) {
              const k = p.id.replace(/\/+$/, '').toLowerCase();
              if (!seen.has(k)) { seen.add(k); out.push(p); }
            }
          }
          return out;
        })
    : podSearch(q, { country: 'US' });

  const [gaR, lvR, olR, iaR, iaPhraseR, podR, rwR, ihR] = await Promise.allSettled([
    gaSearch(q),
    lvSearch(q),
    olSearch(q),
    iaSearch(q),
    arabic ? iaSearchPhrase(q) : Promise.resolve([]),
    podSearches,
    arabic ? rawySearch(q, { max: 12 }) : Promise.resolve([]),
    arabic ? ihSearch(q, { max: 8 }) : Promise.resolve([]),
  ]);

  const ga = gaR.status === 'fulfilled' ? gaR.value : [];
  const lv = lvR.status === 'fulfilled' ? lvR.value : [];
  const ol = olR.status === 'fulfilled' ? olR.value : [];
  const ia = [...(iaPhraseR.status === 'fulfilled' ? iaPhraseR.value : []), ...(iaR.status === 'fulfilled' ? iaR.value : [])];
  const pod = podR.status === 'fulfilled' ? podR.value : [];
  const rw = rwR.status === 'fulfilled' ? rwR.value : [];
  const ih = ihR.status === 'fulfilled' ? ihR.value : [];

  const byKey = new Map();
  const keyOf = (title, author) => `${normAr(norm(title))}|${normAr(norm(author || '')).split(' ').pop() || ''}`;
  const entry = (title, author) => {
    const k = keyOf(title, author);
    if (!byKey.has(k)) {
      byKey.set(k, { key: k, title, author: author || null, cover: null, language: null, year: null, sources: [] });
    }
    return byKey.get(k);
  };

  for (const b of rw) {
    if (!b.title) continue;
    const e = entry(b.title, b.author);
    e.language = e.language || b.language || 'ar';
    pushSource(e, { src: 'rw', id: b.id, cover: b.cover || null });
  }

  for (const b of ih) {
    if (!b.title) continue;
    const e = entry(b.title, b.author);
    e.language = e.language || b.language || 'ar';
    pushSource(e, { src: 'ih', id: b.id, cover: b.cover || null });
  }

  for (const it of ga.slice(0, 12)) {
    const { author, title } = splitGaTitle(it.rawTitle);
    if (!title) continue;
    const e = entry(title, author);
    e.cover = e.cover || it.cover;
    pushSource(e, { src: 'ga', id: it.slug, cover: it.cover });
  }

  for (const b of lv) {
    const author = b.authors?.[0] ? `${b.authors[0].first_name || ''} ${b.authors[0].last_name || ''}`.trim() : null;
    const e = entry(b.title, author);
    e.cover = e.cover || b.coverart_jpg || b.coverart_thumbnail || null;
    e.language = e.language || (b.language || '').toLowerCase() || null;
    pushSource(e, {
      src: 'lv',
      id: String(b.id),
      cover: b.coverart_jpg || b.coverart_thumbnail || null,
      totalSecs: parseInt(b.totaltimesecs, 10) || null,
      chapters: parseInt(b.num_sections, 10) || null,
    });
  }

  for (const b of ia) {
    const e = entry(b.title, b.creator);
    e.cover = e.cover || b.cover;
    e.year = e.year || b.year;
    pushSource(e, { src: 'ia', id: b.id, cover: b.cover });
  }

  for (const p of pod) {
    const e = entry(p.title, p.author);
    e.cover = e.cover || p.cover;
    e.language = e.language || p.language || null;
    pushSource(e, { src: 'pod', id: p.id, cover: p.cover });
  }

  // Open Library: enrich covers/author/year/language on existing playable entries only (no 0-source ghost books)
  const playable = [...byKey.values()].filter((e) => e.title && e.sources.length > 0 && norm(e.title).length > 1);
  for (const d of ol) {
    const dt = normAr(norm(d.title || ''));
    if (dt.length < 3) continue;
    const olCover = d.cover_i ? `https://covers.openlibrary.org/b/id/${d.cover_i}-M.jpg` : null;
    const olAuthor = d.author_name?.[0] || null;
    for (const e of playable) {
      const et = normAr(norm(e.title));
      if (et === dt || et.includes(dt) || dt.includes(et)) {
        if (!e.cover && olCover) e.cover = olCover;
        if (!e.author && olAuthor) e.author = olAuthor;
        if (!e.year && d.first_publish_year) e.year = d.first_publish_year;
        if (!e.language && d.language?.length) e.language = d.language[0];
      }
    }
  }

  const nq = normAr(norm(q));
  const qWords = nq.split(' ').filter(Boolean);
  const STRUCTURED = new Set(['rw', 'ga', 'lv', 'ih']);
  const score = (e) => {
    const nt = normAr(norm(e.title));
    const na = normAr(norm(e.author || ''));
    const hay = `${nt} ${na}`;
    let s = 0;
    if (nt === nq) s += 6;
    else if (nt.startsWith(nq)) s += 4;
    else if (nt.includes(nq)) s += 3;
    if (na && na.includes(nq)) s += 5;
    const hits = arabic ? arWordHits(qWords, hay) : qWords.filter((w) => hay.includes(w)).length;
    e._overlap = hits;
    s += hits * 1.5;
    if (hits === qWords.length) s += 2;
    s += Math.min(e.sources.length, 2) * 0.5;
    if (e.sources.some((src) => STRUCTURED.has(src.src))) s += 0.6;
    if (e.cover) s += 0.25;
    e._score = s;
    e._series = extractSeriesIndex(e.title);
    return s;
  };

  let pool = playable;
  pool.forEach(score);
  if (arabic) {
    // word-level relevance: every query word must match a whole word (see arWordHits)
    const full = pool.filter((e) => e._overlap === qWords.length);
    if (full.length) pool = full;
    else {
      const relevant = pool.filter((e) => e._overlap > 0);
      if (relevant.length) pool = relevant;
    }
  }

  const baseTitle = (t) => normAr(norm(t)).replace(/\b\d+\b/g, '').replace(/\s+/g, ' ').trim();
  const sorted = pool.sort((a, b) => {
    if (Math.abs(b._score - a._score) <= 1.2 && a._series !== b._series && baseTitle(a.title) === baseTitle(b.title)) {
      return a._series - b._series;
    }
    if (b._score !== a._score) return b._score - a._score;
    if (a._series !== b._series) return a._series - b._series;
    return 0;
  });

  const top = sorted.slice(0, 24);
  // fill missing covers (Open Library / Google Books) on the visible results only
  await Promise.allSettled(top.slice(0, 8).map(async (e) => {
    if (!e.cover) {
      const c = await coverLookup(e.title, e.author);
      if (c) e.cover = c;
    } else if ((e.sources || []).some((s) => s.src === 'ia')) {
      // prefer the Asir Al-Kutub retail cover over the archive.org scan
      const a = await asirCover(e.title).catch(() => null);
      if (a) e.cover = a;
    }
  }));
  const results = top.map(({ _overlap, _score, _series, ...clean }) => clean);

  return json({
    query: q,
    count: results.length,
    providers: {
      goldenaudiobooks: ga.length,
      librivox: lv.length,
      openlibrary: ol.length,
      archive: ia.length,
      podcasts: pod.length,
      rawy: rw.length,
      islamhouse: ih.length,
    },
    results,
  });
}
