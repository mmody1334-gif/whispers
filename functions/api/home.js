// GET /api/home
// Curated home rows for the app (server-driven content).
import { json, gaCategory, splitGaTitle, lvLatest, iaSearch, podSearch } from './_shared.js';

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
// novels/books, excluding Quran recitations (رواية also names a recitation recension there)
  const arR = await iaSearch('(title:\u0631\u0648\u0627\u064A\u0629 OR title:\u0643\u062A\u0627\u0628 \u0645\u0633\u0645\u0648\u0639) AND NOT title:(\u0645\u0635\u062D\u0641 OR \u0642\u0631\u0622\u0646 OR \u0648\u0631\u0634 OR \u062D\u0641\u0635 OR \u0633\u0648\u0631\u0629\u0020\u004F\u0052\u0020\u0627\u0644\u0628\u062E\u0627\u0631\u064A\u0020\u004F\u0052\u0020\u0645\u0633\u0644\u0645\u0020\u004F\u0052\u0020\u0631\u0642\u064A\u0629\u0020\u004F\u0052\u0020\u0623\u0630\u0643\u0627\u0631)', { langFilter: true, max: 30 }).catch(() => []);
  // JS-side filter: Arabic morphology defeats IA's title: exclusion tokens (ال prefix)
  const arBlock = /(مصحف|قرآن|قران|البخاري|صحيح|مسلم|رقية|أذكار|اذكار|حديث|سيرة|فقه|تفسير|أنبياء|انبياء|تلاوة|دعاء|أذان|تكبير|منشاوي|عفاسي)/;
  // MijoBooks uploads coherent full Arabic novels; merge them in, deduped by title
  const mijoR = await iaSearch('creator:(MijoBooks)', { max: 20 }).catch(() => []);
  const seenTitles = new Set();
  const arItems = [...arR, ...mijoR]
    .filter((b) => /[\u0600-\u06FF]/.test(b.title) && !arBlock.test(b.title))
    .filter((b) => { const k = b.title.replace(/\s+/g, ' '); if (seenTitles.has(k)) return false; seenTitles.add(k); return true; })
    .slice(0, 12);
  if (arItems.length) {
    rows.push({
      key: 'arabic-novels',
      title: 'Arabic novels',
      titleAr: '\u0631\u0648\u0627\u064A\u0627\u062A \u0639\u0631\u0628\u064A\u0629',
      items: arItems.map((b) => ({
        title: b.title,
        author: b.creator,
        cover: b.cover,
        sources: [{ src: 'ia', id: b.id, cover: b.cover }],
      })),
    });
  }

  // Arabic audiobook/story podcasts (RSS enclosures, real playable MP3s)
  const arPodSets = await Promise.allSettled([
    podSearch('\u0631\u0648\u0627\u064A\u0627\u062A \u0635\u0648\u062A\u064A\u0629', { country: 'EG' }),
    podSearch('\u0631\u0648\u0627\u064A\u0627\u062A', { country: 'SA' }),
  ]);
  const podSeen = new Set();
  const arPods = [];
  for (const r of arPodSets) {
    if (r.status !== 'fulfilled') continue;
    for (const p of r.value) {
      if (podSeen.has(p.id) || arBlock.test(p.title || '')) continue;
      podSeen.add(p.id);
      arPods.push(p);
    }
  }
  if (arPods.length) {
    rows.push({
      key: 'arabic-podcasts',
      title: 'Arabic story podcasts',
      titleAr: '\u0628\u0648\u062F\u0643\u0627\u0633\u062A \u0631\u0648\u0627\u064A\u0627\u062A \u0648\u0642\u0635\u0635',
      items: arPods.slice(0, 10).map((p) => ({
        title: p.title,
        author: p.author,
        cover: p.cover,
        sources: [{ src: 'pod', id: p.id, cover: p.cover }],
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
