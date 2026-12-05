// GET /api/home
// Curated home rows for the app (server-driven content).
import {
  json, coverLookup, gaCategory, splitGaTitle, lvLatest, iaSearch, podSearch,
  rawyFeatured, ihLatest,
} from './_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, OPTIONS', 'Access-Control-Allow-Headers': 'Range, Content-Type' } });
}

const GA_ROWS = [
  { key: 'bestsellers', title: 'Bestsellers', titleAr: 'الأكثر مبيعًا', slug: 'bestsellers' },
  { key: 'fantasy', title: 'Fantasy', titleAr: 'فانتازيا', slug: 'audio-fantasy' },
  { key: 'romance', title: 'Romance', titleAr: 'رومانسي', slug: 'audiobooks-romance' },
  { key: 'mystery', title: 'Mystery', titleAr: 'غموض', slug: 'mystery' },
];

const AR_LIBRIVOX_CLASSICS = [
  { key: 'ia:kalilawadimna_2608_librivox', title: 'كليلة ودمنة', author: 'عبد الله بن المقفع', cover: null, sources: [{ src: 'ia', id: 'kalilawadimna_2608_librivox', cover: null }] },
  { key: 'ia:tabai_al-istibdad_wa-masari_al-istibad_1903_librivox', title: 'طبائع الاستبداد ومصارع الاستعباد', author: 'عبد الرحمن الكواكبي', cover: null, sources: [{ src: 'ia', id: 'tabai_al-istibdad_wa-masari_al-istibad_1903_librivox', cover: null }] },
  { key: 'ia:kitab_adab_dunya_1107_librivox', title: 'أدب الدنيا والدين', author: 'أبو الحسن الماوردي', cover: null, sources: [{ src: 'ia', id: 'kitab_adab_dunya_1107_librivox', cover: null }] },
];

export async function onRequestGet() {
  const rows = [];
  const arBlock = /(مصحف|قرآن|قران|البخاري|صحيح|مسلم|رقية|أذكار|اذكار|حديث|فقه|تفسير|تلاوة|دعاء|أذان|تكبير|منشاوي|عفاسي)/;

  const [arR, mijoR, rwR, ihR, podEG, podSA, podBooks, catsR, lvR] = await Promise.allSettled([
    iaSearch('(title:\u0631\u0648\u0627\u064A\u0629 OR title:\u0643\u062A\u0627\u0628 \u0645\u0633\u0645\u0648\u0639) AND NOT title:(\u0645\u0635\u062D\u0641 OR \u0642\u0631\u0622\u0646 OR \u0648\u0631\u0634 OR \u062D\u0641\u0635 OR \u0633\u0648\u0631\u0629 OR \u0627\u0644\u0628\u062E\u0627\u0631\u064A OR \u0645\u0633\u0644\u0645 OR \u0631\u0642\u064A\u0629 OR \u0623\u0630\u0643\u0627\u0631)', { langFilter: true, max: 30 }),
    iaSearch('creator:(MijoBooks)', { max: 20 }),
    rawyFeatured(12),
    ihLatest(10),
    podSearch('روايات صوتية', { country: 'EG', max: 8 }),
    podSearch('كتب صوتية', { country: 'SA', max: 8 }),
    podSearch('قصص وحكايات', { country: 'EG', max: 6 }),
    Promise.allSettled(GA_ROWS.map((r) => gaCategory(r.slug, 12))),
    lvLatest(12),
  ]);

  // 1. Arabic novels (Internet Archive)
  const iaRaw = [
    ...(arR.status === 'fulfilled' ? arR.value : []),
    ...(mijoR.status === 'fulfilled' ? mijoR.value : []),
  ];
  const seenTitles = new Set();
  const arItems = iaRaw
    .filter((b) => /[\u0600-\u06FF]/.test(b.title) && !arBlock.test(b.title))
    .filter((b) => {
      const k = b.title.replace(/\s+/g, ' ');
      if (seenTitles.has(k)) return false;
      seenTitles.add(k);
      return true;
    })
    .slice(0, 12);
  if (arItems.length) {
    rows.push({
      key: 'arabic-novels',
      title: 'Arabic novels',
      titleAr: 'روايات عربية',
      items: arItems.map((b) => ({
        key: `ia:${b.id}`,
        title: b.title,
        author: b.creator,
        cover: b.cover,
        sources: [{ src: 'ia', id: b.id, cover: b.cover }],
      })),
    });
  }

  // 2. Rawy Arabic Library (2,500+ books)
  const rwItems = rwR.status === 'fulfilled' ? rwR.value : [];
  if (rwItems.length) {
    rows.push({
      key: 'arabic-rawy',
      title: 'Rawy Arabic Library',
      titleAr: 'مكتبة راوي العربية',
      items: rwItems.map((b) => ({
        key: `rw:${b.id}`,
        title: b.title,
        author: b.author,
        cover: b.cover,
        sources: [{ src: 'rw', id: b.id, cover: b.cover }],
      })),
    });
  }

  // 3. Arabic story podcasts (Fyyd + iTunes)
  const podSeen = new Set();
  const arPods = [];
  for (const r of [podEG, podSA, podBooks]) {
    if (r.status !== 'fulfilled') continue;
    for (const p of r.value) {
      const pk = p.id.replace(/\/+$/, '').toLowerCase();
      if (podSeen.has(pk) || arBlock.test(p.title || '')) continue;
      podSeen.add(pk);
      arPods.push(p);
    }
  }
  if (arPods.length) {
    rows.push({
      key: 'arabic-podcasts',
      title: 'Arabic story podcasts',
      titleAr: 'بودكاست روايات وقصص',
      items: arPods.slice(0, 10).map((p) => ({
        key: `pod:${p.id}`,
        title: p.title,
        author: p.author,
        cover: p.cover,
        sources: [{ src: 'pod', id: p.id, cover: p.cover }],
      })),
    });
  }

  // 4. Arabic audiobooks (IslamHouse + LibriVox Arabic classics)
  const ihItems = (ihR.status === 'fulfilled' ? ihR.value : []).map((b) => ({
    key: `ih:${b.id}`,
    title: b.title,
    author: b.author,
    cover: b.cover,
    sources: [{ src: 'ih', id: b.id, cover: b.cover }],
  }));
  const arBooks = [...AR_LIBRIVOX_CLASSICS, ...ihItems].slice(0, 12);
  if (arBooks.length) {
    rows.push({
      key: 'arabic-books',
      title: 'Arabic audiobooks',
      titleAr: 'كتب صوتية عربية',
      items: arBooks,
    });
  }

  // 5. GoldenAudiobooks curated categories
  const cats = catsR.status === 'fulfilled' ? catsR.value : [];
  cats.forEach((c, i) => {
    if (c.status !== 'fulfilled' || !c.value.length) return;
    rows.push({
      key: GA_ROWS[i].key,
      title: GA_ROWS[i].title,
      titleAr: GA_ROWS[i].titleAr,
      items: c.value.map((it) => {
        const { author, title } = splitGaTitle(it.rawTitle);
        return {
          key: `ga:${it.slug}`,
          title,
          author,
          cover: it.cover,
          sources: [{ src: 'ga', id: it.slug, cover: it.cover }],
        };
      }),
    });
  });

  // 6. LibriVox latest
  const lv = lvR.status === 'fulfilled' ? lvR.value : [];
  if (lv.length) {
    rows.push({
      key: 'librivox-latest',
      title: 'Fresh from LibriVox',
      titleAr: 'جديد LibriVox',
      items: lv.map((b) => ({
        key: `lv:${b.id}`,
        title: b.title,
        author: b.authors?.[0] ? `${b.authors[0].first_name || ''} ${b.authors[0].last_name || ''}`.trim() : null,
        cover: b.coverart_jpg || b.coverart_thumbnail || null,
        sources: [{ src: 'lv', id: String(b.id), cover: b.coverart_jpg || b.coverart_thumbnail || null }],
      })),
    });
  }

  // Fill missing covers: ia items get services/img, others look up Open Library / Google Books.
  const blank = [];
  for (const row of rows) for (const item of row.items || []) if (!item.cover) blank.push(item);
  await Promise.allSettled(blank.slice(0, 16).map(async (item) => {
    const iaSrc = (item.sources || []).find((s) => s.src === 'ia');
    if (iaSrc?.id) { item.cover = `https://archive.org/services/img/${iaSrc.id}`; return; }
    const c = await coverLookup(item.title, item.author).catch(() => null);
    if (c) item.cover = c;
  }));
  return json({ rows });
}
