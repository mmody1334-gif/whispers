// GET /api/author?name=<name>&role=author|narrator
// Aggregates all audiobooks by an author or narrator across providers.
import {
  json, err, CORS, norm, normAr, extractSeriesIndex,
  rawyByPerson, iaSearch, iaSearchPhrase, ihCachedPool,
  gaSearch, splitGaTitle, lvSearch, podSearch,
} from './_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: CORS });
}

function pushSource(e, srcObj) {
  if (!srcObj?.src || !srcObj?.id) return;
  if (!e.sources.some((s) => s.src === srcObj.src && s.id === srcObj.id)) {
    e.sources.push(srcObj);
  }
}

export async function onRequestGet({ request }) {
  const url = new URL(request.url);
  const name = (url.searchParams.get('name') || '').trim();
  const role = url.searchParams.get('role') === 'narrator' ? 'narrator' : 'author';
  if (name.length < 2) return err('name too short', 400);

  const arabic = /[\u0600-\u06FF]/.test(name);
  const nName = normAr(norm(name));
  const tokens = nName.split(' ').filter(Boolean);
  const matchesPerson = (candidate) => {
    const nc = normAr(norm(candidate || ''));
    return Boolean(nc && (nc === nName || nc.includes(nName) || nName.includes(nc) || (tokens.length > 0 && tokens.every((t) => nc.includes(t)))));
  };

  const [rwR, iaCreatorR, iaPhraseR, ihPoolR, gaR, lvR, podR] = await Promise.allSettled([
    rawyByPerson(name, role, { max: 40 }),
    iaSearch(`creator:("${name}")`, { max: 20 }),
    role !== 'narrator' && arabic ? iaSearchPhrase(name, { max: 15 }) : Promise.resolve([]),
    ihCachedPool(),
    role !== 'narrator' ? gaSearch(name) : Promise.resolve([]),
    role !== 'narrator' ? lvSearch(name) : Promise.resolve([]),
    podSearch(name, { country: arabic ? 'EG' : 'US', max: 8 }),
  ]);

  const byKey = new Map();
  const entry = (title, author, year = null, language = null) => {
    const k = normAr(norm(title));
    if (!byKey.has(k)) {
      byKey.set(k, {
        key: '',
        title,
        author: author || (role === 'author' ? name : null),
        cover: null,
        language,
        year,
        sources: [],
      });
    }
    return byKey.get(k);
  };

  if (rwR.status === 'fulfilled') {
    for (const b of rwR.value) {
      if (!b.title) continue;
      const e = entry(b.title, b.author, null, 'ar');
      pushSource(e, { src: 'rw', id: b.id, cover: null });
    }
  }

  const iaList = [
    ...(iaCreatorR.status === 'fulfilled' ? iaCreatorR.value : []),
    ...(iaPhraseR.status === 'fulfilled' ? iaPhraseR.value : []),
  ];
  for (const b of iaList) {
    if (!b.title) continue;
    if (b.creator && !matchesPerson(b.creator) && !normAr(norm(b.title)).includes(nName)) continue;
    const e = entry(b.title, b.creator || (role === 'author' ? name : null), b.year, arabic ? 'ar' : null);
    pushSource(e, { src: 'ia', id: b.id, cover: b.cover });
  }

  if (ihPoolR.status === 'fulfilled') {
    for (const x of ihPoolR.value) {
      const authors = (x.prepared_by || []).map((p) => p.title || '').join(' ');
      if (!matchesPerson(authors) && !normAr(norm(x.title || '')).includes(nName)) continue;
      const e = entry(x.title, x.prepared_by?.[0]?.title || name, null, 'ar');
      pushSource(e, { src: 'ih', id: String(x.id), cover: null });
    }
  }

  if (gaR.status === 'fulfilled') {
    for (const it of gaR.value.slice(0, 12)) {
      const { author, title } = splitGaTitle(it.rawTitle);
      if (!title) continue;
      if (!matchesPerson(author) && !normAr(norm(title)).includes(nName)) continue;
      const e = entry(title, author || name, null, 'en');
      e.cover = e.cover || it.cover;
      pushSource(e, { src: 'ga', id: it.slug, cover: it.cover });
    }
  }

  if (lvR.status === 'fulfilled') {
    for (const b of lvR.value) {
      const author = b.authors?.[0] ? `${b.authors[0].first_name || ''} ${b.authors[0].last_name || ''}`.trim() : null;
      if (!matchesPerson(author)) continue;
      const e = entry(b.title, author, null, (b.language || '').toLowerCase() || null);
      const cov = b.coverart_jpg || b.coverart_thumbnail || null;
      e.cover = e.cover || cov;
      pushSource(e, { src: 'lv', id: String(b.id), cover: cov });
    }
  }

  if (podR.status === 'fulfilled') {
    for (const p of podR.value) {
      if (!matchesPerson(p.author) && !normAr(norm(p.title || '')).includes(nName)) continue;
      const e = entry(p.title, p.author || name, null, p.language || null);
      e.cover = e.cover || p.cover;
      pushSource(e, { src: 'pod', id: p.id, cover: p.cover });
    }
  }

  const books = [...byKey.values()]
    .filter((e) => e.title && e.sources.length > 0)
    .map((e) => ({ ...e, key: `${e.sources[0].src}:${e.sources[0].id}` }))
    .sort((a, b) => {
      const sa = extractSeriesIndex(a.title);
      const sb = extractSeriesIndex(b.title);
      if (sa !== sb) return sa - sb;
      return a.title.localeCompare(b.title, 'ar');
    });

  return json({ name, role, count: books.length, books });
}
