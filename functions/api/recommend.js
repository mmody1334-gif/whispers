// GET /api/recommend?authors=...&titles=...&exclude=...&lang=ar|en
// Smart recommendations seeded by the user's history & saved books.
import {
  json, CORS, norm, normAr, arWordHits,
  rawyByPerson, rawySearch, rawyByCategory, rawyFeatured,
  ihLatest, iaSearch, iaSearchPhrase, gaSearch, gaCategory, splitGaTitle,
} from './_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: CORS });
}

function splitParam(raw, max) {
  return String(raw || '')
    .split(/[|,]/)
    .map((s) => s.trim())
    .filter((s) => s.length >= 2)
    .slice(0, max);
}

export async function onRequestGet({ request }) {
  const url = new URL(request.url);
  const authors = splitParam(url.searchParams.get('authors'), 3);
  const titles = splitParam(url.searchParams.get('titles'), 3);
  const excludeRaw = splitParam(url.searchParams.get('exclude'), 60);
  const lang = url.searchParams.get('lang') === 'en' ? 'en' : 'ar';

  const excludeKeys = new Set(excludeRaw);
  const excludeTitles = new Set(excludeRaw.map((x) => normAr(norm(x))).filter(Boolean));
  for (const t of titles) excludeTitles.add(normAr(norm(t)));

  const tasks = [];

  // strict person match for author-seeded candidates: every name word must appear
  // as a whole word in the title or author, so "عمرو عبد الحميد" never matches other عبد الحميدs
  const personOk = (a) => (b) => {
    const words = normAr(norm(a)).split(' ').filter(Boolean);
    if (!words.length) return false;
    const hay = normAr(norm(`${b.title || ''} ${b.author || b.creator || ''}`));
    return arWordHits(words, hay) === words.length;
  };

  for (const a of authors.slice(0, 2)) {
    const isAr = /[\u0600-\u06FF]/.test(a);
    const ok = personOk(a);
    tasks.push(
      rawyByPerson(a, 'author', { max: 10 }).then((list) => list.filter(ok).map((b) => ({ ...b, _src: 'rw', _pts: 6 }))),
      iaSearch(`creator:("${a}")`, { max: 8 }).then((list) => list.filter(ok).map((b) => ({ ...b, author: b.creator, _src: 'ia', _pts: 5 }))),
      isAr ? iaSearchPhrase(a, { max: 8 }).then((list) => list.filter(ok).map((b) => ({ ...b, author: b.creator, _src: 'ia', _pts: 5 }))) : Promise.resolve([]),
    );
    if (!isAr) {
      tasks.push(gaSearch(a).then((list) => list.slice(0, 6).map((it) => {
        const { author, title } = splitGaTitle(it.rawTitle);
        return { id: it.slug, title, author, cover: it.cover, _src: 'ga', _pts: 5 };
      })));
    }
  }

  for (const t of titles.slice(0, 2)) {
    const isAr = /[\u0600-\u06FF]/.test(t);
    tasks.push(
      rawySearch(t, { max: 6 }).then(async (list) => {
        const out = list.map((b) => ({ ...b, _src: 'rw', _pts: 3.5 }));
        const cat = list.find((b) => b.category)?.category;
        if (cat) {
          const catBooks = await rawyByCategory(cat, { max: 8 }).catch(() => []);
          for (const cb of catBooks) out.push({ ...cb, _src: 'rw', _pts: 4 });
        }
        return out;
      }),
    );
    if (isAr) {
      tasks.push(iaSearchPhrase(t, { max: 6 }).then((list) => list.map((b) => ({ ...b, author: b.creator, _src: 'ia', _pts: 3 }))));
    } else {
      tasks.push(gaSearch(t).then((list) => list.slice(0, 6).map((it) => {
        const { author, title } = splitGaTitle(it.rawTitle);
        return { id: it.slug, title, author, cover: it.cover, _src: 'ga', _pts: 3.5 };
      })));
    }
  }

  const settled = await Promise.allSettled(tasks);
  let candidates = [];
  for (const r of settled) {
    if (r.status === 'fulfilled' && Array.isArray(r.value)) candidates.push(...r.value);
  }

  if (candidates.length < 6) {
    const [fbRw, fbIh, fbGa] = await Promise.allSettled([
      lang === 'ar' ? rawyFeatured(12) : Promise.resolve([]),
      lang === 'ar' ? ihLatest(6) : Promise.resolve([]),
      lang === 'en' ? gaCategory('bestsellers', 10) : Promise.resolve([]),
    ]);
    if (fbRw.status === 'fulfilled') candidates.push(...fbRw.value.map((b) => ({ ...b, _src: 'rw', _pts: 2 })));
    if (fbIh.status === 'fulfilled') candidates.push(...fbIh.value.map((b) => ({ ...b, _src: 'ih', _pts: 1.5 })));
    if (fbGa.status === 'fulfilled') {
      candidates.push(...fbGa.value.map((it) => {
        const { author, title } = splitGaTitle(it.rawTitle);
        return { id: it.slug, title, author, cover: it.cover, _src: 'ga', _pts: 2 };
      }));
    }
  }

  const byTitle = new Map();
  const STRUCTURED = new Set(['rw', 'ga', 'lv', 'ih']);
  for (const c of candidates) {
    if (!c?.id || !c?.title) continue;
    const srcKey = `${c._src}:${c.id}`;
    const nt = normAr(norm(c.title));
    if (!nt || excludeKeys.has(srcKey) || excludeTitles.has(nt)) continue;

    if (!byTitle.has(nt)) {
      byTitle.set(nt, {
        key: srcKey,
        title: c.title,
        author: c.author || null,
        cover: c.cover || null,
        language: c.language || (lang === 'ar' ? 'ar' : null),
        year: c.year || null,
        sources: [{ src: c._src, id: String(c.id), cover: c.cover || null }],
        _score: (c._pts || 1) + (STRUCTURED.has(c._src) ? 1 : 0) + (c.cover ? 0.25 : 0),
      });
    } else {
      const existing = byTitle.get(nt);
      if (!existing.sources.some((s) => s.src === c._src && s.id === String(c.id))) {
        existing.sources.push({ src: c._src, id: String(c.id), cover: c.cover || null });
        existing._score += 0.5;
      }
      if (!existing.cover && c.cover) existing.cover = c.cover;
      if (!existing.author && c.author) existing.author = c.author;
    }
  }

  const items = [...byTitle.values()]
    .sort((a, b) => b._score - a._score)
    .slice(0, 16)
    .map(({ _score, ...clean }) => clean);

  return json({ count: items.length, items });
}
