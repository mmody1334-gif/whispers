// GET /api/search?q=...
// Unified search: GoldenAudiobooks (audio) + LibriVox (audio) + Open Library (metadata/covers).
import { json, err, norm, normAr, gaSearch, splitGaTitle, lvSearch, olSearch, iaSearch, iaSearchPhrase, podSearch } from './_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, OPTIONS', 'Access-Control-Allow-Headers': 'Range, Content-Type' } });
}

export async function onRequestGet({ request }) {
  const url = new URL(request.url);
  const q = (url.searchParams.get('q') || '').trim();
  if (q.length < 2) return err('query too short', 400);

  const arabic = /[\u0600-\u06FF]/.test(q);
  // Arabic podcasts live under several storefronts; merge EG/SA/AE and dedupe by feed
  const podSearches = arabic
    ? Promise.allSettled([podSearch(q, { country: 'EG' }), podSearch(q, { country: 'SA' }), podSearch(q, { country: 'AE' })])
        .then((rs) => {
          const seen = new Set();
          const out = [];
          for (const r of rs) if (r.status === 'fulfilled') for (const p of r.value) if (!seen.has(p.id)) { seen.add(p.id); out.push(p); }
          return out;
        })
    : podSearch(q, { country: 'US' });
  const [gaR, lvR, olR, iaR, iaPhraseR, podR] = await Promise.allSettled([
    gaSearch(q),
    lvSearch(q),
    olSearch(q),
    iaSearch(q),
    arabic ? iaSearchPhrase(q) : Promise.resolve([]),
    podSearches,
  ]);
  const ga = gaR.status === 'fulfilled' ? gaR.value : [];
  const lv = lvR.status === 'fulfilled' ? lvR.value : [];
  const ol = olR.status === 'fulfilled' ? olR.value : [];
  // phrase-targeted IA hits first - they are the ones the query actually names
  const ia = [...(iaPhraseR.status === 'fulfilled' ? iaPhraseR.value : []), ...(iaR.status === 'fulfilled' ? iaR.value : [])];
  const pod = podR.status === 'fulfilled' ? podR.value : [];

  const byKey = new Map();
  const keyOf = (title, author) => `${norm(title)}|${norm(author || '').split(' ').pop() || ''}`;
  const entry = (title, author) => {
    const k = keyOf(title, author);
    if (!byKey.has(k)) {
      byKey.set(k, { key: k, title, author: author || null, cover: null, language: null, year: null, sources: [] });
    }
    return byKey.get(k);
  };

  for (const it of ga.slice(0, 12)) {
    const { author, title } = splitGaTitle(it.rawTitle);
    if (!title) continue;
    const e = entry(title, author);
    e.cover = e.cover || it.cover;
    e.sources.push({ src: 'ga', id: it.slug, cover: it.cover });
  }

  for (const b of lv) {
    const author = b.authors?.[0] ? `${b.authors[0].first_name || ''} ${b.authors[0].last_name || ''}`.trim() : null;
    const e = entry(b.title, author);
    e.cover = e.cover || b.coverart_jpg || b.coverart_thumbnail || null;
    e.language = e.language || (b.language || '').toLowerCase() || null;
    e.sources.push({
      src: 'lv',
      id: String(b.id),
      cover: b.coverart_jpg || b.coverart_thumbnail || null,
      totalSecs: parseInt(b.totaltimesecs) || null,
      chapters: parseInt(b.num_sections) || null,
    });
  }

  for (const b of ia) {
    const e = entry(b.title, b.creator);
    e.cover = e.cover || b.cover;
    e.year = e.year || b.year;
    e.sources.push({ src: 'ia', id: b.id, cover: b.cover });
  }

  for (const p of pod) {
    const e = entry(p.title, p.author);
    e.cover = e.cover || p.cover;
    e.sources.push({ src: 'pod', id: p.id, cover: p.cover });
  }

  // Open Library: enrich covers/language/year, and add title-only matches at the end
  for (const d of ol) {
    const author = d.author_name?.[0] || null;
    const e = entry(d.title, author);
    e.cover = e.cover || (d.cover_i ? `https://covers.openlibrary.org/b/id/${d.cover_i}-M.jpg` : null);
    e.year = e.year || d.first_publish_year || null;
    if (!e.language && d.language?.length) e.language = d.language[0];
  }

  const nq = normAr(norm(q));
  const qWords = nq.split(' ').filter(Boolean);
  const score = (e) => {
    const nt = normAr(norm(e.title));
    const na = normAr(norm(e.author || ''));
    const hay = `${nt} ${na}`;
    let s = 0;
    if (nt === nq) s += 6;
    else if (nt.startsWith(nq)) s += 4;
    else if (nt.includes(nq)) s += 3;
    if (na && na.includes(nq)) s += 5; // the query names the author
    const hits = qWords.filter((w) => hay.includes(w)).length;
    e._overlap = hits;
    s += hits * 1.5;
    if (hits === qWords.length) s += 2;
    s += Math.min(e.sources.length, 2) * 0.5;
    if (e.cover) s += 0.25;
    return s;
  };
  let pool = [...byKey.values()].filter((e) => e.title && norm(e.title).length > 1);
  pool.forEach(score); // sets _overlap
  if (arabic) {
    // Arabic broad search returns heavy unrelated noise (mushafs, ruqya sets):
    // keep only entries that share at least one folded token with the query.
    const relevant = pool.filter((e) => e._overlap > 0);
    if (relevant.length) pool = relevant;
  }
  const results = pool
    .sort((a, b) => score(b) - score(a))
    .slice(0, 24);

  return json({
    query: q,
    count: results.length,
    providers: { goldenaudiobooks: ga.length, librivox: lv.length, openlibrary: ol.length, archive: ia.length, podcasts: pod.length },
    results,
  });
}
