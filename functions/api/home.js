// GET /api/home
// Curated home rows for the app (server-driven content).
import { json, gaCategory, splitGaTitle, lvLatest, iaSearch } from './_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, OPTIONS', 'Access-Control-Allow-Headers': 'Range, Content-Type' } });
}

const GA_ROWS = [
  { key: 'bestsellers', title: 'Bestsellers', titleAr: 'الأكثر مبيعًا', slug: 'bestsellers' },
  { key: 'fantasy', title: 'Fantasy', titleAr: 'فانتازيا', slug: 'audio-fantasy' },
  { key: 'romance', title: 'Romance', titleAr: 'رومانسي', slug: 'audiobooks-romance' },
  { key: 'mystery', title: 'Mystery', titleAr: 'غموض', slug: 'mystery' },
];

export async function onRequestGet() {
  const rows = [];

  // Arabic novels first (the owner's top priority): Internet Archive Arabic audio
  const arR = await iaSearch('\u0631\u0648\u0627\u064A\u0629 \u0635\u0648\u062A\u064A\u0629', { arabic: true, max: 12 }).catch(() => []);
  if (arR.length) {
    rows.push({
      key: 'arabic-novels',
      title: 'Arabic novels',
      titleAr: '\u0631\u0648\u0627\u064A\u0627\u062A \u0639\u0631\u0628\u064A\u0629',
      items: arR.map((b) => ({
        title: b.title,
        author: b.creator,
        cover: b.cover,
        sources: [{ src: 'ia', id: b.id, cover: b.cover }],
      })),
    });
  }

  const cats = await Promise.allSettled(GA_ROWS.map((r) => gaCategory(r.slug, 12)));
  cats.forEach((c, i) => {
    if (c.status !== 'fulfilled' || !c.value.length) return;
    rows.push({
      key: GA_ROWS[i].key,
      title: GA_ROWS[i].title,
      titleAr: GA_ROWS[i].titleAr,
      items: c.value.map((it) => {
        const { author, title } = splitGaTitle(it.rawTitle);
        return { title, author, cover: it.cover, sources: [{ src: 'ga', id: it.slug, cover: it.cover }] };
      }),
    });
  });

  const lvR = await lvLatest(12).catch(() => []);
  if (lvR.length) {
    rows.push({
      key: 'librivox-latest',
      title: 'Fresh from LibriVox',
      titleAr: 'جديد LibriVox',
      items: lvR.map((b) => ({
        title: b.title,
        author: b.authors?.[0] ? `${b.authors[0].first_name || ''} ${b.authors[0].last_name || ''}`.trim() : null,
        cover: b.coverart_jpg || b.coverart_thumbnail || null,
        sources: [{ src: 'lv', id: String(b.id), cover: b.coverart_jpg || b.coverart_thumbnail || null }],
      })),
    });
  }

  return json({ rows });
}
