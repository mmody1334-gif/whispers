// Shared helpers for whispers API (Cloudflare Pages Functions)

export const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Methods': 'GET, OPTIONS',
  'Access-Control-Allow-Headers': 'Range, Content-Type',
};

export function json(data, status = 200, extra = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'public, max-age=300', ...CORS, ...extra },
  });
}

export function err(message, status = 500) {
  return json({ error: message }, status, { 'Cache-Control': 'no-store' });
}

export async function fetchText(url, ms = 9000, cacheTtl = 300) {
  const res = await fetch(url, {
    signal: AbortSignal.timeout(ms),
    headers: {
      'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36',
      Accept: 'text/html,application/xhtml+xml,application/json,application/xml,text/xml,*/*',
    },
    cf: { cacheTtl, cacheEverything: false },
  });
  if (!res.ok) throw new Error(`fetch ${res.status} for ${url}`);
  return res.text();
}

export async function fetchJson(url, ms = 9000, cacheTtl = 300) {
  return JSON.parse(await fetchText(url, ms, cacheTtl));
}

const ENTITIES = {
  amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", '#39': "'", '#8217': '’', '#8216': '‘',
  '#8220': '“', '#8221': '”', '#8211': '–', '#8212': '—', '#038': '&', '#8230': '…', nbsp: ' ',
};
export function decodeEntities(s = '') {
  return String(s)
    .replace(/&#x([0-9a-fA-F]+);/g, (m, h) => String.fromCodePoint(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (m, d) => String.fromCodePoint(parseInt(d, 10)))
    .replace(/&([a-zA-Z]+);/g, (m, e) => ENTITIES[e] ?? m);
}

export function stripTags(s = '') {
  return decodeEntities(String(s).replace(/<[^>]+>/g, ' ')).replace(/\s+/g, ' ').trim();
}

export function toLatinDigits(s = '') {
  return String(s)
    .replace(/[\u0660-\u0669]/g, (c) => String(c.charCodeAt(0) - 0x0660))
    .replace(/[\u06F0-\u06F9]/g, (c) => String(c.charCodeAt(0) - 0x06F0));
}

export function norm(s = '') {
  return toLatinDigits(decodeEntities(s))
    .replace(/[\u064B-\u065F\u0670\u0640]/g, '')
    .toLowerCase()
    .replace(/[’‘]/g, "'")
    .replace(/\b(audiobook|audio book|unabridged|free online|free)\b/g, ' ')
    .replace(/[^\p{L}\p{N} ]/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

// Arabic-fold for matching: strip diacritics/tatweel, unify alef/ya/taa-marbuta/waw-hamza, convert digits.
export function normAr(s = '') {
  return toLatinDigits(String(s))
    .replace(/[\u064B-\u065F\u0670\u0640]/g, '')
    .replace(/[\u0623\u0625\u0622\u0671]/g, '\u0627')
    .replace(/\u0649/g, '\u064A')
    .replace(/\u0626/g, '\u064A')
    .replace(/\u0624/g, '\u0648')
    .replace(/\u0629/g, '\u0647');
}

// Word-level Arabic match: whole words only, tolerating a leading "ال" on either side.
// Kills substring false positives like "ارض" matching inside "الفارضية".
export function arWordHits(queryWords, hay) {
  // strip a leading conjunction و and/or article ال, keeping a >=3-char stem to avoid over-strip
  const bare = (w) => {
    const b = w.replace(/^\u0648(?=\u0627\u0644)/, '').replace(/^\u0627\u0644/, '');
    return b.length >= 3 ? b : w;
  };
  const hayWords = new Set();
  for (const w of String(hay).split(' ').filter(Boolean)) {
    hayWords.add(w);
    hayWords.add(bare(w));
  }
  let hits = 0;
  for (const w of queryWords) {
    if (!w) continue;
    if (hayWords.has(w) || hayWords.has(bare(w))) hits++;
  }
  return hits;
}

// Match a book title against the Asir title map: all significant slug words must
// appear in the normalized title (single-word slugs must be >=4 chars).
const ASIR_STOP = new Set(['سلسله', 'اجزاء', 'الجزء', 'جزء', 'روايه', 'كتاب', 'ال']);
export function asirTitleCover(title) {
  const t = normAr(norm(title || ''));
  if (!t) return null;
  const twords = new Set(t.split(' ').filter(Boolean));
  let best = null;
  for (const [key, val] of Object.entries(ASIR_TITLES)) {
    const words = val.w || key.split(' ').filter((w) => !ASIR_STOP.has(w) && w.length >= 2);
    if (!words.length) continue;
    if (words.length === 1 && (words[0].length < 4 || !t.split(' ').slice(0, 3).includes(words[0]))) continue;
    if (words.every((w) => twords.has(w))) { best = val.c || val; if (words.length >= 2) break; }
  }
  return best;
}

// Cover lookup by title (+author): Asir Al-Kutub (عصير الكتب) retail covers first,
// then Open Library, then Google Books.
export async function coverLookup(title, author, { timeoutMs = 5000 } = {}) {
  const t = String(title || '').trim();
  if (!t) return null;
  const asir = asirTitleCover(t);
  if (asir) return asir;
  try {
    const q = author
      ? `title=${encodeURIComponent(t)}&author=${encodeURIComponent(author)}`
      : `q=${encodeURIComponent(t)}`;
    const d = await fetchJson(`https://openlibrary.org/search.json?${q}&fields=cover_i&limit=1`, timeoutMs);
    const ci = d?.docs?.[0]?.cover_i;
    if (ci) return `https://covers.openlibrary.org/b/id/${ci}-M.jpg`;
  } catch { /* fall through */ }
  try {
    const q = `intitle:${t}` + (author ? `+inauthor:${author}` : '');
    const d = await fetchJson(`https://www.googleapis.com/books/v1/volumes?q=${encodeURIComponent(q)}&fields=items(volumeInfo(imageLinks))&maxResults=1`, timeoutMs);
    const thumb = d?.items?.[0]?.volumeInfo?.imageLinks?.thumbnail;
    if (thumb) return String(thumb).replace(/^http:\/\//, 'https://');
  } catch { /* no cover found */ }
  return null;
}

// Asir Al-Kutub (aseeralkotb.com): search page is Cloudflare-challenge gated by a
// JS-set cookie; replay it and scrape the first result card whose slug/img matches
// every normalized title word.
export async function asirCover(title, timeoutMs = 5000) {
  const url = `https://www.aseeralkotb.com/ar/search?q=${encodeURIComponent(title)}`;
  const UA = 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36';
  const get = async (cookie) => {
    const res = await fetch(url, {
      signal: AbortSignal.timeout(timeoutMs),
      headers: { 'User-Agent': UA, Accept: 'text/html', ...(cookie ? { Cookie: cookie } : {}) },
      cf: { cacheTtl: 3600, cacheEverything: false },
    });
    if (!res.ok) throw new Error(`asir ${res.status}`);
    return res.text();
  };
  let html = await get(null);
  const ck = html.match(/AserElKotb=([a-f0-9]{16,})/);
  if (ck && html.length < 10000) html = await get(`AserElKotb=${ck[1]}`);
  const words = norm(title).split(/\s+/).filter((w) => w.length >= 2);
  if (!words.length) return null;
  const re = /href="https:\/\/www\.aseeralkotb\.com\/ar\/books\/([^"]+)"[^>]*>([\s\S]*?)<\/a>/g;
  let m;
  while ((m = re.exec(html))) {
    const img = m[2].match(/(https:\/\/cdn\.aseeralkotb\.com\/storage\/media\/[^\s"]+?\.(?:webp|jpg|jpeg|png))/);
    if (!img) continue;
    const hay = norm(decodeURIComponent(m[1]) + ' ' + decodeURIComponent(img[1]));
    if (words.every((w) => hay.includes(w))) return img[1];
  }
  return null;
}

// ---- Chapter & Book Ordering Engine ----

const NAT_COLLATOR = new Intl.Collator('ar', { numeric: true, sensitivity: 'base' });

const AR_UNITS = {
  اول: 1, اولي: 1, حادي: 1, حاديه: 1, واحد: 1, واحده: 1,
  ثاني: 2, ثانيه: 2, اثنين: 2, اتنين: 2, ثنتين: 2,
  ثالث: 3, ثالثه: 3, ثلاثه: 3, ثلاث: 3,
  رابع: 4, رابعه: 4, اربعه: 4, اربع: 4,
  خامس: 5, خامسه: 5, خمسه: 5, خمس: 5,
  سادس: 6, سادسه: 6, سته: 6, ست: 6,
  سابع: 7, سابعه: 7, سبعه: 7, سبع: 7,
  ثامن: 8, ثامنه: 8, ثمانيه: 8, ثمان: 8,
  تاسع: 9, تاسعه: 9, تسعه: 9, تسع: 9,
  عاشر: 10, عاشره: 10, عشره: 10, عشر: 10,
};

const AR_TENS = {
  عشرون: 20, عشرين: 20,
  ثلاثون: 30, ثلاثين: 30,
  اربعون: 40, اربعين: 40,
  خمسون: 50, خمسين: 50,
  ستون: 60, ستين: 60,
  سبعون: 70, سبعين: 70,
  ثمانون: 80, ثمانين: 80,
  تسعون: 90, تسعين: 90,
};

const UNIT_PATTERN = '(?:اولي?|حادي[هة]?|واحد[هة]?|ثاني[هة]?|اثنين|اتنين|ثالث[هة]?|ثلاث[هة]?|رابع[هة]?|اربع[هة]?|خامس[هة]?|خمس[هة]?|سادس[هة]?|ست[هة]?|سابع[هة]?|سبع[هة]?|ثامن[هة]?|ثماني?[هة]?|تاسع[هة]?|تسع[هة]?|عاشر[هة]?|عشر[هة]?)';
const TENS_PATTERN = '(?:عشرون|عشرين|ثلاثون|ثلاثين|اربعون|اربعين|خمسون|خمسين|ستون|ستين|سبعون|سبعين|ثمانون|ثمانين|تسعون|تسعين)';

const PROLOGUE_RE = /(?:^|[\s_\-:./])(?:ال?مقدم[هة]|تمهيد|مدخل|استهلال|تقديم|افتتاحي[هة]|prologue|intro(?:duction)?|preface)(?:$|[\s_\-:./])/i;
const EPILOGUE_RE = /(?:^|[\s_\-:./])(?:ال?خاتم[هة]|ال?نهاي[هة]|ال?اخير[هة]?|epilogue|outro|conclusion)(?:$|[\s_\-:./])/i;

export function parseArabicOrdinal(str = '') {
  const s = normAr(String(str)).toLowerCase().trim();
  if (!s) return null;
  if (PROLOGUE_RE.test(s)) return 0;
  if (EPILOGUE_RE.test(s)) return 999999;

  // Compound 21..99: e.g., "الثالث والعشرون" / "ثلاثة وعشرين"
  const comp20 = new RegExp(`(?:^|[\\s_\\-:.])(?:ال)?(${UNIT_PATTERN})\\s+و\\s*(?:ال)?(${TENS_PATTERN})(?:$|[\\s_\\-:.])`).exec(s);
  if (comp20) {
    const u = AR_UNITS[comp20[1].replace(/^ال/, '')];
    const t = AR_TENS[comp20[2].replace(/^ال/, '')];
    if (u && t) return t + u;
  }

  // Compound 11..19: e.g., "الحادي عشر" / "الثانية عشرة"
  const comp10 = new RegExp(`(?:^|[\\s_\\-:.])(?:ال)?(${UNIT_PATTERN})\\s+(?:ال)?عشر[هة]?(?:$|[\\s_\\-:.])`).exec(s);
  if (comp10) {
    const u = AR_UNITS[comp10[1].replace(/^ال/, '')];
    if (u && u >= 1 && u <= 9) return 10 + u;
  }

  // Exact tens 20..90
  const tensM = new RegExp(`(?:^|[\\s_\\-:.])(?:ال)?(${TENS_PATTERN})(?:$|[\\s_\\-:.])`).exec(s);
  if (tensM) {
    const t = AR_TENS[tensM[1]];
    if (t) return t;
  }

  // Units 1..10
  const unitM = new RegExp(`(?:^|[\\s_\\-:.])(?:ال)?(${UNIT_PATTERN})(?:$|[\\s_\\-:.])`).exec(s);
  if (unitM) {
    const u = AR_UNITS[unitM[1]];
    if (u) return u;
  }

  return null;
}

function stripNumericNoise(s = '') {
  return toLatinDigits(normAr(String(s)))
    .replace(/\b(?:32|48|64|96|128|160|192|256|320)\s*k(?:bps|b)?\b/gi, ' ')
    .replace(/\b20\d{6}\b/g, ' ')
    .replace(/\b(?:19\d{2}|20[0-3]\d)\b/g, ' ');
}

const AR_OR_NUM = `(?:\\d{1,4}|(?:ال)?${UNIT_PATTERN}(?:\\s+(?:و\\s*)?(?:ال)?(?:${TENS_PATTERN}|عشر[هة]?))?|(?:ال)?${TENS_PATTERN})`;

export function extractOrderKey(text = '', meta = {}) {
  const cleaned = stripNumericNoise(text);
  let group = meta.season ?? null;
  let item = meta.track ?? meta.episode ?? null;

  if (PROLOGUE_RE.test(cleaned)) {
    return { group: group ?? 0, item: 0 };
  }
  if (EPILOGUE_RE.test(cleaned)) {
    return { group: group ?? 0, item: 999999 };
  }

  const parseVal = (raw) => {
    if (!raw) return null;
    const d = /^\d+$/.test(raw.trim()) ? parseInt(raw.trim(), 10) : parseArabicOrdinal(raw);
    return Number.isFinite(d) ? d : null;
  };

  if (group == null) {
    const gm = new RegExp(`(?:مجلد|المجلد|كتاب|الكتاب|قسم|القسم|شريط|الشريط|موسم|الموسم|cd|disc|disk|vol|volume|book|season)\\s*[-_.:#]*\\s*(${AR_OR_NUM})`, 'i').exec(cleaned);
    if (gm) group = parseVal(gm[1]);
  }

  const subRe = new RegExp(`(?:فصل|الفصل|باب|الباب|حلقه|الحلقه|درس|الدرس|لوحه|اللوحه|chapter|chap|ch|ep|episode|track|section|sec)\\s*[-_.:#]*\\s*(${AR_OR_NUM})`, 'i');
  const partRe = new RegExp(`(?:جزء|الجزء|part|pt)\\s*[-_.:#]*\\s*(${AR_OR_NUM})`, 'i');

  if (group == null) {
    const pm = partRe.exec(cleaned);
    const sm = subRe.exec(cleaned);
    if (pm && sm) {
      group = parseVal(pm[1]);
      if (item == null) item = parseVal(sm[1]);
    }
  }

  if (item == null) {
    const im = subRe.exec(cleaned) || partRe.exec(cleaned);
    if (im) item = parseVal(im[1]);
  }

  if (item == null) {
    const shortM = /(?:^|[\s_\-.])(?:ج|ف|ح|p)\s*[-_.:#]*\s*(\d{1,4})(?:$|[\s_\-.])/i.exec(cleaned);
    if (shortM) item = parseInt(shortM[1], 10);
  }

  if (item == null) {
    const ordOnly = parseArabicOrdinal(cleaned);
    if (ordOnly != null) item = ordOnly;
  }

  if (item == null) {
    const lead = /^\s*(\d{1,4})(?:[\s_\-.]|$)/.exec(cleaned);
    const trail = /(?:[\s_\-.]|^)(\d{1,4})\s*$/.exec(cleaned);
    if (lead) item = parseInt(lead[1], 10);
    else if (trail) item = parseInt(trail[1], 10);
  }

  return { group, item };
}

function parseTrackNum(v) {
  if (v == null) return null;
  const s = toLatinDigits(String(v)).trim();
  const m = /^(\d{1,4})(?:\s*\/\s*\d+)?$/.exec(s);
  return m ? parseInt(m[1], 10) : null;
}

function fileBasename(url = '') {
  try {
    const p = decodeURIComponent(new URL(url).pathname.split('/').pop() || '');
    return p.replace(/\.[a-z0-9]{2,5}$/i, '');
  } catch {
    return String(url);
  }
}

export function sortAndVerifyChapters(chapters, { isPodcast = false, isSerial = false, trustProviderOrder = false } = {}) {
  const seenUrl = new Set();
  const unique = [];
  for (const ch of chapters || []) {
    if (!ch || !ch.url || seenUrl.has(ch.url)) continue;
    seenUrl.add(ch.url);
    unique.push(ch);
  }

  const decorated = unique.map((ch, idx) => {
    const base = ch._rawName ? String(ch._rawName).replace(/\.[a-z0-9]{2,5}$/i, '') : fileBasename(ch.url);
    const metaOrder = ch._metaOrder != null && Number.isFinite(Number(ch._metaOrder)) ? Number(ch._metaOrder) : null;
    const metaSeason = ch._metaSeason != null && Number.isFinite(Number(ch._metaSeason)) ? Number(ch._metaSeason) : null;
    const metaTrack = parseTrackNum(ch._metaTrack ?? ch._metaEpisode ?? null);
    const titleKey = extractOrderKey(ch.title || '', { season: metaSeason, track: metaTrack });
    const fileKey = extractOrderKey(base, { season: metaSeason, track: metaTrack });
    const group = metaSeason ?? titleKey.group ?? fileKey.group ?? null;
    const item = metaOrder ?? metaTrack ?? titleKey.item ?? fileKey.item ?? null;
    return {
      ch,
      idx,
      base,
      metaOrder,
      metaSeason,
      metaTrack,
      pubDateMs: typeof ch._pubDateMs === 'number' && Number.isFinite(ch._pubDateMs) ? ch._pubDateMs : null,
      group,
      item,
    };
  });

  let sorted = decorated;

  if (trustProviderOrder) {
    const hasMeta = decorated.filter((x) => x.metaOrder != null || x.item != null).length;
    if (hasMeta >= Math.ceil(decorated.length * 0.5)) {
      sorted = [...decorated].sort((a, b) => {
        const ga = a.group ?? 0;
        const gb = b.group ?? 0;
        if (ga !== gb) return ga - gb;
        const ia = a.metaOrder ?? a.item ?? Infinity;
        const ib = b.metaOrder ?? b.item ?? Infinity;
        if (ia !== ib) return ia - ib;
        return a.idx - b.idx;
      });
    }
  } else if (isPodcast) {
    const numbered = decorated.filter((x) => x.metaTrack != null || x.item != null);
    const distinct = new Set(numbered.map((x) => `${x.group ?? 0}:${x.metaTrack ?? x.item}`));
    if (numbered.length >= Math.max(2, Math.ceil(decorated.length * 0.4)) && distinct.size >= 2) {
      sorted = [...decorated].sort((a, b) => {
        const ga = a.group ?? 0;
        const gb = b.group ?? 0;
        if (ga !== gb) return ga - gb;
        const ia = a.metaTrack ?? a.item ?? Infinity;
        const ib = b.metaTrack ?? b.item ?? Infinity;
        if (ia !== ib) return ia - ib;
        if (a.pubDateMs != null && b.pubDateMs != null && a.pubDateMs !== b.pubDateMs) return a.pubDateMs - b.pubDateMs;
        return a.idx - b.idx;
      });
    } else {
      // Check if RSS pubDates are reverse-chronological (newest first)
      let descPairs = 0;
      let totalPairs = 0;
      for (let i = 1; i < decorated.length; i++) {
        const prev = decorated[i - 1].pubDateMs;
        const curr = decorated[i].pubDateMs;
        if (prev != null && curr != null && prev !== curr) {
          totalPairs++;
          if (prev > curr) descPairs++;
        }
      }
      if ((totalPairs > 0 && descPairs / totalPairs >= 0.6) && (isSerial || decorated.length >= 2)) {
        sorted = [...decorated].reverse();
      }
    }
  } else {
    const withKeys = decorated.filter((x) => x.metaTrack != null || x.item != null);
    const distinct = new Set(withKeys.map((x) => `${x.group ?? 0}:${x.metaTrack ?? x.item}`));
    if (withKeys.length >= Math.max(2, Math.ceil(decorated.length * 0.5)) && distinct.size >= 2) {
      sorted = [...decorated].sort((a, b) => {
        const ga = a.group ?? 0;
        const gb = b.group ?? 0;
        if (ga !== gb) return ga - gb;
        const ia = a.metaTrack ?? a.item ?? Infinity;
        const ib = b.metaTrack ?? b.item ?? Infinity;
        if (ia !== ib) return ia - ib;
        const nc = NAT_COLLATOR.compare(a.ch.title || a.base, b.ch.title || b.base);
        if (nc !== 0) return nc;
        return a.idx - b.idx;
      });
    } else if (decorated.length > 1) {
      // Natural filename sort fallback (handles 01, 2, 10)
      sorted = [...decorated].sort((a, b) => {
        const nc = NAT_COLLATOR.compare(a.base, b.base);
        return nc !== 0 ? nc : a.idx - b.idx;
      });
    }
  }

  const cleaned = sorted.map((d, i) => ({
    n: i + 1,
    title: d.ch.title || null,
    url: d.ch.url,
    secs: d.ch.secs != null && Number.isFinite(Number(d.ch.secs)) && Number(d.ch.secs) > 0 ? Math.round(Number(d.ch.secs)) : null,
  }));

  const allHaveSecs = cleaned.length > 0 && cleaned.every((c) => c.secs != null);
  const totalSecs = allHaveSecs ? cleaned.reduce((acc, c) => acc + c.secs, 0) : null;
  return { chapters: cleaned, orderVerified: true, totalSecs };
}

export function extractSeriesIndex(title = '') {
  const s = stripNumericNoise(title);
  const m1 = new RegExp(`(?:الجزء|جزء|الكتاب|كتاب|الموسم|موسم|book|part|vol|volume)\\s*[-_.:#]*\\s*(${AR_OR_NUM})`, 'i').exec(s);
  if (m1) {
    const v = /^\d+$/.test(m1[1].trim()) ? parseInt(m1[1].trim(), 10) : parseArabicOrdinal(m1[1]);
    if (v != null && v < 1000) return v;
  }
  const m2 = /(?:^|\s)(\d{1,2})(?:\s|$)/.exec(s);
  if (m2) return parseInt(m2[1], 10);
  return Infinity;
}

// ---- GoldenAudiobooks parsing ----
const GA = 'https://goldenaudiobooks.com';

export function parseGaList(html) {
  const items = [];
  const liRe = /<li class="ilovewp-post[\s\S]*?<\/li>/g;
  let m;
  while ((m = liRe.exec(html)) !== null) {
    const block = m[0];
    const a = /<h2 class="title-post"><a href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/.exec(block);
    if (!a) continue;
    const url = a[1];
    const rawTitle = stripTags(a[2]);
    const imgM = /<img[^>]+src="([^"]+)"[^>]*srcset="([^"]+)"/.exec(block);
    let cover = null;
    if (imgM) {
      const cand = imgM[2].split(',').map((s) => s.trim().split(' ')).filter((p) => p[0]);
      cand.sort((x, y) => parseInt(y[1]) - parseInt(x[1]));
      cover = cand[0]?.[0] || imgM[1];
    } else {
      cover = /<img[^>]+src="([^"]+)"/.exec(block)?.[1] || null;
    }
    if (cover) cover = cover.replace(/-\d+x\d+(\.(?:jpe?g|png|webp))(\?.*)?$/i, '$1');
    const cats = [...block.matchAll(/category\/([a-z0-9-]+)\//g)].map((c) => c[1]);
    const slug = new URL(url).pathname.replace(/\//g, '');
    items.push({ url, slug, rawTitle, cover, categories: [...new Set(cats)] });
  }
  return items;
}

export function splitGaTitle(rawTitle) {
  const clean = decodeEntities(rawTitle).trim();
  const parts = clean.split(/\s+[–—-]\s+/).filter((p) => !/^goldenaudiobooks?$/i.test(p.trim()));
  const stripTail = (t) => t.replace(/\s+audiobook(\s+free(\s+online)?)?\s*$/i, '').trim();
  if (parts.length >= 2) {
    return { author: parts[0].trim(), title: stripTail(parts.slice(1).join(' – ')) };
  }
  return { author: null, title: stripTail(parts[0] || '') };
}

export async function gaSearch(q) {
  const html = await fetchText(`${GA}/?s=${encodeURIComponent(q)}`);
  return parseGaList(html);
}

export async function gaCategory(slug, max = 15) {
  const html = await fetchText(`${GA}/category/${slug}/`);
  return parseGaList(html).slice(0, max);
}

export async function gaBook(urlOrSlug) {
  const url = urlOrSlug.startsWith('http') ? urlOrSlug : `${GA}/${urlOrSlug}/`;
  const html = await fetchText(url);
  const og = (p) => new RegExp(`<meta property="og:${p}" content="([^"]+)"`).exec(html)?.[1];
  const { author, title } = splitGaTitle(stripTags(og('title') || ''));
  const desc = stripTags(og('description') || '');
  let cover = og('image') || null;
  if (!cover) {
    const imgs = [...html.matchAll(/<img[^>]+src="(https:\/\/goldenaudiobooks\.com\/wp-content\/uploads\/[^"]+)"[^>]*srcset="([^"]+)"/g)];
    for (const im of imgs) {
      const cand = im[2].split(',').map((s) => s.trim().split(' ')).filter((p) => p[0]);
      cand.sort((x, y) => parseInt(y[1]) - parseInt(x[1]));
      if (cand[0] && parseInt(cand[0][1]) >= 300) { cover = cand[0][0]; break; }
    }
    if (!cover) cover = imgs[0]?.[1] || null;
  }
  if (cover) cover = cover.replace(/-\d+x\d+(\.(?:jpe?g|png|webp))(\?.*)?$/i, '$1');
  const seen = new Set();
  const rawChapters = [];
  for (const mm of html.matchAll(/https:\/\/ipaudio\.club\/[^"'<>\\\s]+?\.mp3/g)) {
    const u = mm[0].replace(/\?_=.*$/, '');
    if (seen.has(u)) continue;
    seen.add(u);
    rawChapters.push({ n: rawChapters.length + 1, title: null, url: u, secs: null });
  }
  const sorted = sortAndVerifyChapters(rawChapters);
  return { url, title, author, description: desc, cover, chapters: sorted.chapters, totalSecs: sorted.totalSecs };
}

// ---- LibriVox ----
const LV = 'https://librivox.org/api/feed';

export async function lvSearch(q) {
  const d = await fetchJson(`${LV}/audiobooks/?title=${encodeURIComponent(q)}&format=json&limit=15&extended=1&coverart=1`);
  return d.books || [];
}

export async function lvLatest(max = 15) {
  const d = await fetchJson(`${LV}/audiobooks?format=json&limit=${max}&extended=1&coverart=1&sort_order=desc`);
  return d.books || [];
}

export async function lvBook(id) {
  const d = await fetchJson(`${LV}/audiobooks/id/${encodeURIComponent(id)}?format=json&extended=1&coverart=1`);
  const b = d.books?.[0];
  if (!b) throw new Error('librivox book not found');
  const t = await fetchJson(`${LV}/audiotracks?project_id=${encodeURIComponent(id)}&format=json`);
  const rawChapters = (t.sections || []).map((s) => ({
    _metaOrder: parseInt(s.section_number, 10) || null,
    title: s.title || null,
    url: s.listen_url,
    secs: parseInt(s.playtime, 10) || null,
  }));
  const sorted = sortAndVerifyChapters(rawChapters, { trustProviderOrder: true });
  return { book: b, chapters: sorted.chapters };
}

// ---- Open Library ----
export async function olSearch(q) {
  const d = await fetchJson(
    `https://openlibrary.org/search.json?q=${encodeURIComponent(q)}&limit=15&fields=key,title,author_name,cover_i,language,first_publish_year`
  );
  return d.docs || [];
}

// ---- Internet Archive ----
export function cleanIaTitle(t = '') {
  let s = decodeEntities(t).replace(/_+/g, ' ').trim();
  s = s.replace(/https?:\/\/\S+|www\.\S+|\S+\.(?:com|net|org|io|info)\b/gi, ' ');
  s = s.replace(/\b(y\s*2mate|teacher\s*2all|atvoice|mijobooks?|mp3|mp4|pdf)\b/gi, ' ');
  s = s.replace(/\b\d{2,3}\s*k(?:bps|b)?\b/gi, ' ');
  s = s.replace(/تحميل|برابط مباشر|بجودة صوت عالية|بصيغة|مجانا|مجاناً|تسجيل صوتي/g, ' ');
  s = s.replace(/^\s*(الكتاب المسموع|كتاب مسموع|كتاب صوتي|كتاب صوتى|رواية صوتية|رواية مسموعة|قصة صوتية)[\s\-\u2013\u2014:|:،,]+(ل\s+)?/, '');
  s = s.replace(/^\s*رواية\s+/, '');
  s = s.replace(/\s*[|\u060C,]\s*(كتاب مسموع|كامل|كاملة|مجلة الابتسامة|mp3).*$/, '');
  for (let i = 0; i < 3; i++) {
    const before = s;
    s = s
      .replace(/^[-\u2013\u2014|:：،,;\s]+/, '')
      .replace(/[-\u2013\u2014|:：،,;\s]+(و\s*)?$/, '')
      .replace(/^(و|ل|في)\s+/, '')
      .trim();
    if (s === before) break;
  }
  s = s.replace(/\s+/g, ' ').trim();
  return s.length > 1 ? s : t.trim();
}

export function cleanIaCreator(c) {
  if (!c) return null;
  let s = decodeEntities(String(c)).trim();
  s = s.replace(/https?:\/\/\S+|www\.\S+|\S+\.(com|net|org|io|info)\b/gi, ' ');
  s = s.replace(/\bup[_ ]by[-_ ]?\S*/gi, ' ');
  s = s.replace(/\bMijoBooks?\b/gi, ' ');
  s = s.replace(/^[-\u2013\u2014|:،,;\s]+|[-\u2013\u2014|:،,;\s]+$/g, '');
  s = s.replace(/\s+/g, ' ').trim();
  return s.length > 1 ? s : null;
}

export function chapterTitle(raw, bookTitle) {
  if (!raw) return null;
  const cleanStr = (x) => String(x).replace(/[-\u2013\u2014]/g, ' ').replace(/\s+/g, ' ').trim();
  let s = cleanIaTitle(raw);
  const nb = cleanStr(bookTitle || '');
  if (nb && cleanStr(s).includes(nb)) s = cleanStr(s).replace(nb, ' ');
  s = s.replace(/[-\u2013\u2014|:：،,;]/g, ' ').replace(/\s+/g, ' ').trim();
  if (!s || cleanStr(s) === nb) return null;
  if (/^(الفصل|فصل|الجزء|جزء|الحلقة|حلقة|الأول|الثاني|الثالث|الرابع|الخامس|السادس|الأخير|كامل|كاملة|part|chapter|track|cd|audio)?\s*[\d\u0660-\u0669]*$/i.test(s)) return null;
  return s;
}

const IA_FORMAT_FILTER = 'AND (format:"VBR MP3" OR format:"MP3" OR format:"Ogg Vorbis" OR format:"64Kbps MP3" OR format:"Apple Audio")';

export async function iaSearchPhrase(q, { max = 10 } = {}) {
  const nq = normAr(q);
  const titleClause = nq && nq !== q ? `(title:("${q}") OR title:("${nq}") OR creator:("${q}"))` : `(title:("${q}") OR creator:("${q}"))`;
  const fielded = `${titleClause} AND mediatype:audio ${IA_FORMAT_FILTER}`;
  const url = `https://archive.org/advancedsearch.php?q=${encodeURIComponent(fielded)}` +
    `&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=year&fl[]=downloads&sort[]=downloads+desc&rows=${max}&output=json`;
  const d = await fetchJson(url, 12000);
  return (d.response?.docs || [])
    .map((x) => ({
      id: x.identifier,
      title: cleanIaTitle((Array.isArray(x.title) ? x.title[0] : x.title) || ''),
      creator: cleanIaCreator(Array.isArray(x.creator) ? x.creator[0] : x.creator || null),
      year: parseInt(x.year) || null,
      cover: asirTitleCover(x.title) || (x.identifier ? `https://archive.org/services/img/${x.identifier}` : null),
      phrase: true,
    }))
    .filter((x) => x.id && x.title);
}

export async function iaSearch(q, { langFilter = false, max = 15 } = {}) {
  const lang = langFilter ? ' AND (language:ara OR language:Arabic)' : '';
  const url = `https://archive.org/advancedsearch.php?q=${encodeURIComponent(q + ' AND mediatype:audio ' + IA_FORMAT_FILTER + lang)}` +
    `&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=year&fl[]=downloads&sort[]=downloads+desc&rows=${max}&output=json`;
  const d = await fetchJson(url, 12000);
  return (d.response?.docs || [])
    .map((x) => ({
      id: x.identifier,
      title: cleanIaTitle((Array.isArray(x.title) ? x.title[0] : x.title) || ''),
      creator: cleanIaCreator(Array.isArray(x.creator) ? x.creator[0] : x.creator || null),
      year: parseInt(x.year) || null,
      cover: asirTitleCover(x.title) || (x.identifier ? `https://archive.org/services/img/${x.identifier}` : null),
    }))
    .filter((x) => x.id && x.title);
}

const IA_EXT_RANK = { mp3: 0, m4a: 1, aac: 2, ogg: 3, opus: 4, wav: 5, flac: 6 };

export async function iaBook(id) {
  const d = await fetchJson(`https://archive.org/metadata/${encodeURIComponent(id)}`, 12000);
  const md = d.metadata || {};
  const first = (v) => (Array.isArray(v) ? v[0] : v) || null;
  const bookTitle = cleanIaTitle(first(md.title) || id);
  const allFiles = d.files || [];

  const audioFiles = allFiles.filter(
    (f) => /\.(mp3|m4a|ogg|aac|opus|wav|flac)$/i.test(f.name || '') && !/(^|\/)\.__|__MACOSX/i.test(f.name || '')
  );

  // Deduplicate original vs derivative audio files (e.g. .mp3 vs .ogg vs _64kb.mp3)
  const byStem = new Map();
  for (const f of audioFiles) {
    const rawName = String(f.name || '');
    const extMatch = /\.([a-z0-9]+)$/i.exec(rawName);
    const ext = (extMatch?.[1] || '').toLowerCase();
    const stemSource = f.original ? String(f.original) : rawName;
    const stem = stemSource
      .replace(/(?:_64kb|_128kb|_vbr)?\.[a-z0-9]+$/i, '')
      .toLowerCase();
    const rank = (f.source === 'original' ? 0 : 10) + (IA_EXT_RANK[ext] ?? 9);
    const prev = byStem.get(stem);
    if (!prev || rank < prev.rank) {
      byStem.set(stem, { f, rank });
    }
  }

  const deduped = [...byStem.values()].map((x) => x.f);
  const rawChapters = deduped.slice(0, 250).map((f) => ({
    title: chapterTitle(f.title || (f.name || '').replace(/\.[a-z0-9]+$/i, ''), bookTitle),
    url: `https://archive.org/download/${encodeURIComponent(id)}/${String(f.name).split('/').map(encodeURIComponent).join('/')}`,
    secs: f.length ? Math.round(Number(f.length)) || null : null,
    _metaTrack: f.track ?? null,
    _rawName: f.name || '',
  }));

  const sorted = sortAndVerifyChapters(rawChapters);

  // Real cover image only when uploaded as an original image (never spectrogram/thumb)
  const coverFile = allFiles.find(
    (f) => f.source === 'original'
      && /\.(jpe?g|png|webp)$/i.test(f.name || '')
      && !/thumb|spectrogram|waveform|_itemimage/i.test(f.name || '')
  );
  const cover = asirTitleCover(meta?.metadata?.title)
    || (coverFile
      ? `https://archive.org/download/${encodeURIComponent(id)}/${String(coverFile.name).split('/').map(encodeURIComponent).join('/')}`
      : `https://archive.org/services/img/${encodeURIComponent(id)}`);

  return {
    title: bookTitle,
    author: cleanIaCreator(first(md.creator)),
    description: stripTags(first(md.description) || '').slice(0, 600),
    cover,
    language: first(md.language),
    totalSecs: sorted.totalSecs,
    chapters: sorted.chapters,
  };
}

// ---- Rawy (rawy.net — 2,500+ Arabic audiobooks) ----
import { ASIR_COVERS, ASIR_TITLES } from './asir-covers.js';

const RAWY_BASE = 'https://rawy.net';
const RAWY_AUDIO_BASE = 'https://makhzan.nuqayah.org/rawy';
const RAWY_TTL = 3600_000;
let _rawyCache = { ts: 0, books: null };

export function parseDevalue(arr) {
  if (!Array.isArray(arr) || !arr.length) return null;
  const cache = new Map();
  function resolve(idx) {
    if (idx < 0) {
      if (idx === -1) return undefined;
      if (idx === -3) return NaN;
      if (idx === -4) return Infinity;
      if (idx === -5) return -Infinity;
      return null;
    }
    if (cache.has(idx)) return cache.get(idx);
    const raw = arr[idx];
    if (raw === null || typeof raw !== 'object') return raw;
    if (Array.isArray(raw)) {
      const out = [];
      cache.set(idx, out);
      for (const el of raw) out.push(typeof el === 'number' ? resolve(el) : el);
      return out;
    }
    const out = {};
    cache.set(idx, out);
    for (const [k, v] of Object.entries(raw)) out[k] = typeof v === 'number' ? resolve(v) : v;
    return out;
  }
  return resolve(0);
}

export async function rawyCatalog() {
  if (_rawyCache.books && Date.now() - _rawyCache.ts < RAWY_TTL) {
    return _rawyCache.books;
  }
  const d = await fetchJson(`${RAWY_BASE}/library/__data.json`, 12000, 3600);
  const dataArr = d?.nodes?.[2]?.data || d?.nodes?.find((n) => Array.isArray(n?.data))?.data;
  const root = parseDevalue(dataArr);
  const books = Array.isArray(root?.books) ? root.books : [];
  if (books.length) {
    for (const b of books) b.cover = ASIR_COVERS[String(b.id)] || null;
    _rawyCache = { ts: Date.now(), books };
  }
  return books;
}

export async function rawySearch(q, { max = 12 } = {}) {
  const books = await rawyCatalog();
  const nq = normAr(norm(q));
  const tokens = nq.split(' ').filter(Boolean);
  if (!tokens.length) return [];

  const scored = [];
  for (const b of books) {
    const nt = normAr(norm(b.title || ''));
    const na = normAr(norm(b.author_names || ''));
    const nn = normAr(norm(b.narrator_names || ''));
    const nc = normAr(norm(b.category_name || ''));
    const hay = `${nt} ${na} ${nn} ${nc}`;
    const hits = tokens.filter((w) => hay.includes(w)).length;
    if (hits === 0) continue;
    let s = hits * 2;
    if (nt === nq) s += 10;
    else if (nt.startsWith(nq)) s += 6;
    else if (nt.includes(nq)) s += 4;
    if (na && na.includes(nq)) s += 5;
    if (hits === tokens.length) s += 3;
    if (b.featured) s += 0.5;
    scored.push({ b, s });
  }

  scored.sort((a, b) => b.s - a.s);
  return scored.slice(0, max).map(({ b }) => ({
    id: String(b.id),
    title: b.title,
    author: b.author_names || null,
    narrator: b.narrator_names || null,
    category: b.category_name || null,
    cover: b.cover || null,
    language: 'ar',
    totalSecs: Number(b.duration_secs) || null,
    trackCount: Number(b.track_count) || null,
  }));
}

const RAWY_CURATED_CATS = /أدب عربي|الفكر والثقافة|كتب تاريخية|شعر|الصحة وعلم النفس|الآداب والأخلاق|السيرة النبوية/;

export async function rawyByPerson(name, role = 'author', { max = 40 } = {}) {
  const books = await rawyCatalog();
  const nq = normAr(norm(name));
  const tokens = nq.split(' ').filter(Boolean);
  if (!tokens.length) return [];
  const matches = [];
  for (const b of books) {
    const field = role === 'narrator' ? (b.narrator_names || '') : (b.author_names || '');
    const nf = normAr(norm(field));
    if (!nf) continue;
    if (nf === nq || nf.includes(nq) || tokens.every((t) => nf.includes(t))) {
      matches.push({
        id: String(b.id),
        title: b.title,
        author: b.author_names || null,
        narrator: b.narrator_names || null,
        category: b.category_name || null,
        cover: null,
        language: 'ar',
        totalSecs: Number(b.duration_secs) || null,
        trackCount: Number(b.track_count) || null,
      });
    }
  }
  return matches.slice(0, max);
}

export async function rawyByCategory(categoryName, { excludeIds = new Set(), max = 12 } = {}) {
  const books = await rawyCatalog();
  const nc = normAr(norm(categoryName));
  if (!nc) return [];
  const pool = books.filter((b) => {
    if (excludeIds.has(String(b.id))) return false;
    const cat = normAr(norm(b.category_name || ''));
    return cat && (cat === nc || cat.includes(nc) || nc.includes(cat));
  });
  pool.sort((a, b) => ((b.featured ? 2 : 0) + ((b.track_count || 0) >= 2 ? 1 : 0)) - ((a.featured ? 2 : 0) + ((a.track_count || 0) >= 2 ? 1 : 0)));
  return pool.slice(0, max).map((b) => ({
    id: String(b.id),
    title: b.title,
    author: b.author_names || null,
    narrator: b.narrator_names || null,
    category: b.category_name || null,
    cover: b.cover || null,
    language: 'ar',
  }));
}

export async function rawyFeatured(max = 12) {
  const books = await rawyCatalog();
  const pool = books.filter((b) => RAWY_CURATED_CATS.test(b.category_name || ''));
  const ranked = [...pool].sort((a, b) => {
    const sa = (a.featured ? 4 : 0) + ((a.track_count || 0) >= 2 ? 2 : 0);
    const sb = (b.featured ? 4 : 0) + ((b.track_count || 0) >= 2 ? 2 : 0);
    return sb - sa;
  });
  return ranked.slice(0, max).map((b) => ({
    id: String(b.id),
    title: b.title,
    author: b.author_names || null,
    cover: b.cover || null,
    language: 'ar',
  }));
}

export async function rawyBook(id) {
  const d = await fetchJson(`${RAWY_BASE}/book/${encodeURIComponent(id)}/__data.json`, 12000, 3600);
  const dataArr = d?.nodes?.[2]?.data || d?.nodes?.find((n) => Array.isArray(n?.data))?.data;
  const data = parseDevalue(dataArr);
  const book = data?.book;
  if (!book) throw new Error('rawy book not found');

  const rawChapters = (book.tracks || []).map((t) => ({
    _metaOrder: Number(t.track_number) || null,
    title: t.title || null,
    url: `${RAWY_AUDIO_BASE}/${encodeURIComponent(t.filename)}`,
    secs: Number(t.duration_secs) || null,
  }));
  const sorted = sortAndVerifyChapters(rawChapters, { trustProviderOrder: true });

  return {
    title: book.title,
    author: book.author_names || null,
    narrator: book.narrator_names || null,
    description: stripTags(book.description || '').slice(0, 600),
    cover: ASIR_COVERS[String(id)] || null,
    language: book.language || 'ar',
    totalSecs: Number(book.duration_secs) || sorted.totalSecs,
    chapters: sorted.chapters,
  };
}

// ---- IslamHouse (api3.islamhouse.com v3 — Arabic audio books & series) ----
const IH_API = 'https://api3.islamhouse.com/v3/paV29H2gm56kvLPy/main';
const IH_TTL = 3600_000;
let _ihCache = { ts: 0, items: null };

export async function ihCachedPool() {
  if (_ihCache.items && Date.now() - _ihCache.ts < IH_TTL) return _ihCache.items;
  const pages = await Promise.allSettled([
    fetchJson(`${IH_API}/audios/ar/ar/1/20/json`, 10000, 3600),
    fetchJson(`${IH_API}/audios/ar/ar/2/20/json`, 10000, 3600),
    fetchJson(`${IH_API}/audios/ar/ar/3/20/json`, 10000, 3600),
  ]);
  const seen = new Set();
  const items = [];
  for (const r of pages) {
    if (r.status !== 'fulfilled') continue;
    for (const x of r.value?.data || []) {
      if (!x?.id || seen.has(x.id) || (x.num_attachments || 0) <= 0) continue;
      seen.add(x.id);
      items.push(x);
    }
  }
  if (items.length) _ihCache = { ts: Date.now(), items };
  return items;
}

export async function ihLatest(max = 12) {
  const pool = await ihCachedPool();
  const bookLike = /(كتاب|قراءة صوتية|سلسلة|شرح|رواية|قصة|السيرة)/;
  const ranked = [...pool].sort((a, b) => (bookLike.test(b.title || '') ? 1 : 0) - (bookLike.test(a.title || '') ? 1 : 0));
  return ranked.slice(0, max).map((x) => ({
    id: String(x.id),
    title: x.title,
    author: x.prepared_by?.[0]?.title || null,
    cover: null,
    language: 'ar',
  }));
}

export async function ihSearch(q, { max = 8 } = {}) {
  const pool = await ihCachedPool();
  const nq = normAr(norm(q));
  const tokens = nq.split(' ').filter(Boolean);
  if (!tokens.length) return [];

  const scored = [];
  for (const x of pool) {
    const nt = normAr(norm(x.title || ''));
    const authors = (x.prepared_by || []).map((p) => p.title || '').join(' ');
    const na = normAr(norm(authors));
    const nd = normAr(norm(x.description || ''));
    const hay = `${nt} ${na} ${nd}`;
    const hits = tokens.filter((w) => hay.includes(w)).length;
    if (hits === 0) continue;
    let s = hits * 2;
    if (nt.includes(nq)) s += 5;
    if (na.includes(nq)) s += 4;
    if (hits === tokens.length) s += 2;
    scored.push({ x, s });
  }
  scored.sort((a, b) => b.s - a.s);
  return scored.slice(0, max).map(({ x }) => ({
    id: String(x.id),
    title: x.title,
    author: x.prepared_by?.[0]?.title || null,
    cover: null,
    language: 'ar',
  }));
}

export async function ihBook(id) {
  const d = await fetchJson(`${IH_API}/get-item/${encodeURIComponent(id)}/ar/json`, 12000, 3600);
  if (!d || d.error) throw new Error('islamhouse item not found');
  const audioAtts = (d.attachments || []).filter((a) => {
    const u = String(a.url || '');
    const ext = String(a.extension_type || '');
    return /\.(mp3|m4a|ogg|aac)(\?.*)?$/i.test(u) || /^(mp3|m4a|ogg|aac|audio)$/i.test(ext);
  });
  const rawChapters = audioAtts.map((a, idx) => ({
    _metaOrder: typeof a.order === 'number' ? a.order + 1 : idx + 1,
    title: a.description || null,
    url: String(a.url).replace(/^http:\/\//i, 'https://'),
    secs: null,
  }));
  const sorted = sortAndVerifyChapters(rawChapters, { trustProviderOrder: true });
  return {
    title: d.title,
    author: d.prepared_by?.[0]?.title || null,
    narrator: null,
    description: stripTags(d.description || d.full_description || '').slice(0, 600),
    cover: null,
    language: d.source_language || 'ar',
    totalSecs: sorted.totalSecs,
    chapters: sorted.chapters,
  };
}

// ---- Podcasts (Fyyd + iTunes lookup + RSS enclosures) ----
export async function fyydSearch(q, { max = 10 } = {}) {
  const d = await fetchJson(`https://api.fyyd.de/0.2/search/podcast?term=${encodeURIComponent(q)}&count=${max}`, 10000);
  return (d?.data || [])
    .filter((x) => x.xmlURL && /^https?:\/\//i.test(x.xmlURL))
    .map((x) => ({
      id: String(x.xmlURL).replace(/^http:\/\//i, 'https://'),
      title: x.title,
      author: x.author || null,
      cover: (x.imgURL || x.layoutImageURL || null)?.replace(/^http:\/\//i, 'https://') || null,
      language: x.language || null,
    }));
}

async function itunesSearch(q, { country = 'US', max = 10 } = {}) {
  const target = `https://itunes.apple.com/search?term=${encodeURIComponent(q)}&media=podcast&entity=podcast&country=${country}&limit=${max}`;
  let d = null;
  try {
    d = await fetchJson(target, 9000);
  } catch {
    d = null;
  }
  if (!d || !Array.isArray(d.results)) {
    try {
      const raw = await fetchText(`https://r.jina.ai/${target}`, 12000);
      const start = raw.indexOf('{');
      if (start >= 0) d = JSON.parse(raw.slice(start));
    } catch {
      d = null;
    }
  }
  if (!d || !Array.isArray(d.results)) return [];
  return d.results
    .filter((r) => r.feedUrl)
    .map((r) => ({
      id: String(r.feedUrl).replace(/^http:\/\//i, 'https://'),
      title: r.collectionName,
      author: r.artistName || null,
      cover: (r.artworkUrl600 || r.artworkUrl100 || null)?.replace(/^http:\/\//i, 'https://') || null,
      language: null,
    }));
}

export async function podSearch(q, { country = 'US', max = 10 } = {}) {
  const [fyydR, itunesR] = await Promise.allSettled([
    fyydSearch(q, { max }),
    itunesSearch(q, { country, max }),
  ]);
  const seen = new Set();
  const out = [];
  for (const r of [fyydR, itunesR]) {
    if (r.status !== 'fulfilled') continue;
    for (const p of r.value) {
      const normKey = p.id.replace(/\/+$/, '').toLowerCase();
      if (seen.has(normKey)) continue;
      seen.add(normKey);
      out.push(p);
    }
  }
  return out.slice(0, max);
}

const cdata = (s) => (s ? s.replace(/^<!\[CDATA\[/, '').replace(/\]\]>$/, '').trim() : s);

function parseItunesDuration(raw) {
  if (!raw) return null;
  const s = String(raw).trim();
  if (/^\d+$/.test(s)) return parseInt(s, 10) || null;
  const parts = s.split(':').map((p) => parseInt(p, 10));
  if (parts.some((n) => !Number.isFinite(n))) return null;
  if (parts.length === 3) return parts[0] * 3600 + parts[1] * 60 + parts[2];
  if (parts.length === 2) return parts[0] * 60 + parts[1];
  return null;
}

export function parseFeedXml(xml) {
  const pick = (s, re) => re.exec(s)?.[1]?.trim() || null;
  const chanTitle = cdata(pick(xml, /<title>([\s\S]*?)<\/title>/));
  const rawImg = pick(xml, /<itunes:image[^>]+href="([^"]+)"/) || pick(xml, /<image>[\s\S]*?<url>([^<]+)<\/url>/);
  const chanImg = rawImg ? decodeEntities(rawImg).replace(/^http:\/\//i, 'https://') : null;
  const itunesType = (cdata(pick(xml, /<itunes:type>([\s\S]*?)<\/itunes:type>/)) || '').toLowerCase();
  const isSerial = itunesType === 'serial';
  const lang = cdata(pick(xml, /<language>([\s\S]*?)<\/language>/)) || null;

  const rawChapters = [];
  for (const m of xml.matchAll(/<item>([\s\S]*?)<\/item>/g)) {
    if (rawChapters.length >= 200) break;
    const b = m[1];
    const enc = /<enclosure[^>]+url=["']([^"']+)["']/.exec(b)?.[1];
    const u = enc ? decodeEntities(enc).replace(/^http:\/\//i, 'https://') : null;
    if (!u || !/^https:\/\//.test(u)) continue;
    const pub = cdata(pick(b, /<pubDate>([\s\S]*?)<\/pubDate>/));
    const pubMs = pub ? Date.parse(pub) : NaN;
    const ep = parseInt(cdata(pick(b, /<itunes:episode>([\s\S]*?)<\/itunes:episode>/)) || '', 10);
    const sn = parseInt(cdata(pick(b, /<itunes:season>([\s\S]*?)<\/itunes:season>/)) || '', 10);
    const dur = parseItunesDuration(cdata(pick(b, /<itunes:duration>([\s\S]*?)<\/itunes:duration>/)));
    rawChapters.push({
      title: cdata(pick(b, /<title>([\s\S]*?)<\/title>/)),
      url: u,
      secs: dur,
      _pubDateMs: Number.isFinite(pubMs) ? pubMs : null,
      _metaEpisode: Number.isFinite(ep) ? ep : null,
      _metaSeason: Number.isFinite(sn) ? sn : null,
    });
  }
  if (!rawChapters.length) {
    for (const m of xml.matchAll(/<entry>([\s\S]*?)<\/entry>/g)) {
      if (rawChapters.length >= 200) break;
      const b = m[1];
      const enc = /<link[^>]+rel="enclosure"[^>]+href="([^"]+)"/.exec(b)?.[1]
        || /<link[^>]+href="([^"]+)"[^>]+rel="enclosure"/.exec(b)?.[1];
      const u = enc ? decodeEntities(enc).replace(/^http:\/\//i, 'https://') : null;
      if (!u || !/^https:\/\//.test(u)) continue;
      const pub = cdata(pick(b, /<(?:published|updated)>([\s\S]*?)<\/(?:published|updated)>/));
      const pubMs = pub ? Date.parse(pub) : NaN;
      rawChapters.push({
        title: cdata(pick(b, /<title>([\s\S]*?)<\/title>/)),
        url: u,
        secs: null,
        _pubDateMs: Number.isFinite(pubMs) ? pubMs : null,
      });
    }
  }

  const sorted = sortAndVerifyChapters(rawChapters, { isPodcast: true, isSerial });
  return {
    title: chanTitle,
    author: cdata(pick(xml, /<itunes:author>([\s\S]*?)<\/itunes:author>/)) || null,
    description: stripTags(cdata(pick(xml, /<description>([\s\S]*?)<\/description>/) || '')).slice(0, 600),
    cover: chanImg,
    language: lang,
    totalSecs: sorted.totalSecs,
    chapters: sorted.chapters,
  };
}

export async function podBook(feedUrl) {
  return parseFeedXml(await fetchText(feedUrl, 12000));
}

// ---- paste-a-link extraction (src=lnk) ----

const COVER_OK = [
  /(^|\.)mzstatic\.com$/i, /(^|\.)archive\.org$/i, /(^|\.)librivox\.org$/i,
  /(^|\.)openlibrary\.org$/i, /(^|\.)cloudfront\.net$/i, /(^|\.)amazonaws\.com$/i,
  /(^|\.)googleusercontent\.com$/i, /(^|\.)rss\.com$/i, /(^|\.)libsyn\.com$/i,
  /(^|\.)buzzsprout\.com$/i, /(^|\.)podbean\.com$/i, /(^|\.)simplecastaudio\.com$/i,
  /(^|\.)megaphone\.fm$/i, /(^|\.)omnycontent\.com$/i, /(^|\.)omny\.fm$/i, /(^|\.)acast\.com$/i,
  /(^|\.)transistor\.fm$/i, /(^|\.)captivate\.fm$/i, /(^|\.)ssl\.hwcdn\.net$/i,
  /(^|\.)rawy\.net$/i, /(^|\.)fyyd\.de$/i, /(^|\.)podeo\.co$/i, /(^|\.)islamhouse\.com$/i,
];
export function safeCover(u) {
  if (!u) return null;
  try { return COVER_OK.some((re) => re.test(new URL(u).hostname)) ? u : null; } catch { return null; }
}

const AUDIO_RE = /\.(mp3|m4a|aac|ogg|opus|wav|flac)([?#].*)?$/i;

function absUrl(base, href) {
  try {
    const u = new URL(href, base);
    if (u.protocol === 'http:') u.protocol = 'https:';
    return u.protocol === 'https:' ? u.href : null;
  } catch { return null; }
}

function prettyName(u) {
  try {
    let b = decodeURIComponent(new URL(u).pathname.split('/').pop() || '');
    b = b.replace(AUDIO_RE, '').replace(/[_+.]+/g, ' ').replace(/\s+/g, ' ').trim();
    return b || null;
  } catch { return null; }
}

export async function lnkBook(pageUrl) {
  let target;
  try { target = new URL((pageUrl || '').trim()); } catch { throw new Error('bad_link'); }
  if (target.protocol === 'http:') target.protocol = 'https:';
  if (target.protocol !== 'https:') throw new Error('bad_link');
  const host = target.hostname.toLowerCase();
  if (/(^|\.)(youtube\.com|youtu\.be|youtube-nocookie\.com)$/.test(host)) throw new Error('youtube_blocked');

  if (AUDIO_RE.test(target.pathname)) {
    try {
      const h = await fetch(target.href, {
        method: 'HEAD', signal: AbortSignal.timeout(8000),
        headers: { 'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36' },
      });
      if (h.ok) {
        const ct = (h.headers.get('content-type') || '').toLowerCase();
        if (ct && !ct.startsWith('audio/') && !ct.includes('octet-stream') && !ct.includes('mpeg')) throw new Error('no_audio');
      }
    } catch (e) { if (e.message === 'no_audio') throw e; }
    return {
      title: prettyName(target.href) || host, author: null, description: '', cover: null, language: null, totalSecs: null,
      chapters: [{ n: 1, title: null, url: target.href, secs: null }],
    };
  }

  const res = await fetch(target.href, {
    redirect: 'follow', signal: AbortSignal.timeout(12000),
    headers: {
      'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36',
      Accept: 'text/html,application/rss+xml,application/atom+xml,application/xml,text/xml,audio/*,*/*',
    },
  });
  if (!res.ok) throw new Error(`fetch ${res.status}`);
  const ctype = (res.headers.get('content-type') || '').toLowerCase();
  if (ctype.startsWith('audio/')) {
    return {
      title: prettyName(res.url) || host, author: null, description: '', cover: null, language: null, totalSecs: null,
      chapters: [{ n: 1, title: null, url: res.url, secs: null }],
    };
  }
  const body = (await res.text()).slice(0, 2000000);

  if (ctype.includes('xml') || /^\s*<\?xml|^\s*<(rss|feed|rdf)\b/i.test(body)) {
    const b = parseFeedXml(body);
    if (!b.chapters.length) throw new Error('no_audio');
    b.cover = safeCover(b.cover);
    return b;
  }

  const html = body;
  const meta = (prop) => {
    const re1 = new RegExp(`<meta[^>]+(?:property|name)=["']${prop}["'][^>]+content=["']([^"']+)["']`, 'i').exec(html);
    if (re1) return re1[1].trim();
    return new RegExp(`<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']${prop}["']`, 'i').exec(html)?.[1]?.trim() || null;
  };
  const rawTitle = meta('og:title') || meta('twitter:title') || (/<title[^>]*>([\s\S]*?)<\/title>/i.exec(html)?.[1] || null);
  const title = rawTitle ? stripTags(rawTitle).slice(0, 200) : null;
  const cover = safeCover(meta('og:image') || meta('twitter:image') ? absUrl(res.url, decodeEntities(meta('og:image') || meta('twitter:image'))) : null);
  const found = [];
  const seen = new Set();
  const add = (u) => {
    const a = absUrl(res.url, decodeEntities(u));
    if (a && !seen.has(a) && found.length < 200) { seen.add(a); found.push(a); }
  };
  for (const m of html.matchAll(/<audio[^>]+src=["']([^"']+)["']/gi)) add(m[1]);
  for (const m of html.matchAll(/<source[^>]+src=["']([^"']+)["']/gi)) if (AUDIO_RE.test(m[1]) || /type=["']audio/i.test(m[0])) add(m[1]);
  const oga = meta('og:audio:secure_url') || meta('og:audio');
  if (oga) add(oga);
  for (const m of html.matchAll(/(?:href|src)=["']([^"']+\.(?:mp3|m4a|aac|ogg|opus|wav|flac)(?:\?[^"']*)?)["']/gi)) add(m[1]);
  if (!found.length) throw new Error('no_audio');
  const EXT_RANK = { mp3: 0, m4a: 1, aac: 2, ogg: 3, opus: 4, wav: 5, flac: 6 };
  const byName = new Map();
  for (const u of found) {
    const key = prettyName(u) || u;
    const ext = (AUDIO_RE.exec(u)?.[1] || '').toLowerCase();
    const prev = byName.get(key);
    if (!prev || (EXT_RANK[ext] ?? 9) < (EXT_RANK[prev.ext] ?? 9)) byName.set(key, { u, ext });
  }
  const rawChapters = [...byName.values()].map((f) => ({ title: prettyName(f.u), url: f.u, secs: null }));
  const sorted = sortAndVerifyChapters(rawChapters);
  return {
    title: title || host, author: null, description: '', cover, language: null,
    totalSecs: sorted.totalSecs,
    chapters: sorted.chapters,
  };
}
