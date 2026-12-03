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

export async function fetchText(url, ms = 9000) {
  const res = await fetch(url, {
    signal: AbortSignal.timeout(ms),
    headers: {
      'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36',
      Accept: 'text/html,application/xhtml+xml,application/json,*/*',
    },
    cf: { cacheTtl: 300, cacheEverything: false },
  });
  if (!res.ok) throw new Error(`fetch ${res.status} for ${url}`);
  return res.text();
}

export async function fetchJson(url, ms = 9000) {
  return JSON.parse(await fetchText(url, ms));
}

const ENTITIES = {
  amp: '&', lt: '<', gt: '>', quot: '"', apos: "'", '#39': "'", '#8217': '’', '#8216': '‘',
  '#8220': '“', '#8221': '”', '#8211': '–', '#8212': '—', '#038': '&', '#8230': '…', nbsp: ' ',
};
export function decodeEntities(s = '') {
  return s
    .replace(/&#x([0-9a-fA-F]+);/g, (m, h) => String.fromCodePoint(parseInt(h, 16)))
    .replace(/&#(\d+);/g, (m, d) => String.fromCodePoint(parseInt(d, 10)))
    .replace(/&([a-zA-Z]+);/g, (m, e) => ENTITIES[e] ?? m);
}

export function stripTags(s = '') {
  return decodeEntities(s.replace(/<[^>]+>/g, ' ')).replace(/\s+/g, ' ').trim();
}

export function norm(s = '') {
  return decodeEntities(s)
    .toLowerCase()
    .replace(/[’‘]/g, "'")
    .replace(/\b(audiobook|audio book|unabridged|free online|free)\b/g, ' ')
    .replace(/[^\p{L}\p{N} ]/gu, ' ')
    .replace(/\s+/g, ' ')
    .trim();
}

// Arabic-fold for matching: strip diacritics/tatweel, unify alef/ya/taa-marbuta variants.
export function normAr(s = '') {
  return s
    .replace(/[\u064B-\u065F\u0670\u0640]/g, '')
    .replace(/[\u0623\u0625\u0622\u0671]/g, '\u0627')
    .replace(/\u0649/g, '\u064A')
    .replace(/\u0626/g, '\u064A')
    .replace(/\u0624/g, '\u0648')
    .replace(/\u0629/g, '\u0647');
}

// Targeted archive.org search for Arabic queries: quoted phrase on title/creator,
// so common-word noise (mushafs, ruqya libraries) does not bury real matches.
export async function iaSearchPhrase(q, { max = 10 } = {}) {
  const fielded = `(title:("${q}") OR creator:("${q}")) AND mediatype:audio`;
  const url = `https://archive.org/advancedsearch.php?q=${encodeURIComponent(fielded)}` +
    `&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=year&fl[]=downloads&sort[]=downloads+desc&rows=${max}&output=json`;
  const d = await fetchJson(url, 12000);
  return (d.response?.docs || [])
    .map((x) => ({
      id: x.identifier,
      title: cleanIaTitle((Array.isArray(x.title) ? x.title[0] : x.title) || ''),
      creator: cleanIaCreator(Array.isArray(x.creator) ? x.creator[0] : x.creator || null),
      year: parseInt(x.year) || null,
      cover: null,
      phrase: true,
    }))
    .filter((x) => x.id && x.title);
}

// ---- GoldenAudiobooks parsing ----
const GA = 'https://goldenaudiobooks.com';

export function parseGaList(html) {
  // <li class="ilovewp-post ..."> blocks on search/category pages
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
    const cats = [...block.matchAll(/category\/([a-z0-9-]+)\//g)].map((c) => c[1]);
    const slug = new URL(url).pathname.replace(/\//g, '');
    items.push({ url, slug, rawTitle, cover, categories: [...new Set(cats)] });
  }
  return items;
}

export function splitGaTitle(rawTitle) {
  // "James Clear – Atomic Habits Audiobook - Goldenaudiobooks" -> author + title
  let clean = decodeEntities(rawTitle).trim();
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
  // the book cover is the page's og:image; img tags are mostly related-post thumbs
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
  // upgrade WordPress thumbnails (…-50x50.jpg) to the full-size upload
  if (cover) cover = cover.replace(/-\d+x\d+(\.(?:jpe?g|png|webp))(\?.*)?$/i, '$1');
  // audio chapters: direct mp3 links (ipaudio.club hosts GA files)
  const seen = new Set();
  const chapters = [];
  for (const mm of html.matchAll(/https:\/\/ipaudio\.club\/[^"'<>\\\s]+?\.mp3/g)) {
    const u = mm[0].replace(/\?_=.*$/, '');
    if (seen.has(u)) continue;
    seen.add(u);
    chapters.push({ n: chapters.length + 1, title: null, url: u, secs: null });
  }
  return { url, title, author, description: desc, cover, chapters };
}

// ---- LibriVox ----
const LV = 'https://librivox.org/api/feed';

export async function lvSearch(q) {
  // query-param form: the path form breaks on multi-word titles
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
  const chapters = (t.sections || []).map((s) => ({
    n: parseInt(s.section_number) || null,
    title: s.title || null,
    url: s.listen_url,
    secs: parseInt(s.playtime) || null,
  }));
  return { book: b, chapters };
}

// ---- Open Library ----
export async function olSearch(q) {
  const d = await fetchJson(
    `https://openlibrary.org/search.json?q=${encodeURIComponent(q)}&limit=15&fields=key,title,author_name,cover_i,language,first_publish_year`
  );
  return d.docs || [];
}

// IA titles are upload noise: "تحميل كتاب مسموع : رواية X كامل mp3 برابط مباشر".
// Strip the junk so the app can show a clean title (and a typographic cover when there is no real art).
export function cleanIaTitle(t = '') {
  let s = decodeEntities(t).replace(/_+/g, ' ').trim();
  s = s.replace(/\b(mp3|mp4|128kb|64kb|320kb|pdf)\b/gi, ' ');
  s = s.replace(/تحميل|برابط مباشر|بجودة صوت عالية|بصيغة|مجانا|مجاناً/g, ' ');
  s = s.replace(/^\s*(الكتاب المسموع|كتاب مسموع|كتاب صوتي|كتاب صوتى|رواية صوتية|رواية مسموعة|قصة صوتية)[\s\-\u2013\u2014:|:،,]+(ل\s+)?/, '');
  s = s.replace(/^\s*رواية\s+/, '');
  s = s.replace(/\s*[|\u060C,]\s*(كتاب مسموع|كامل|كاملة|مجلة الابتسامة|mp3).*$/, '');
  // strip leftover separators and lone conjunctions at the edges, repeat until stable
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

// IA "creator" is often the uploader, not the author: handles, brands, sites.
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

// Chapter labels usually repeat the whole book title ("كتاب مسموع رواية X"). Drop the repeat;
// return null when nothing meaningful remains so the app shows its localized "Chapter N".
export function chapterTitle(raw, bookTitle) {
  if (!raw) return null;
  const norm = (x) => String(x).replace(/[-\u2013\u2014]/g, ' ').replace(/\s+/g, ' ').trim();
  let s = cleanIaTitle(raw);
  const nb = norm(bookTitle || '');
  if (nb && norm(s).includes(nb)) s = norm(s).replace(nb, ' ');
  s = s.replace(/[-\u2013\u2014|:：،,;]/g, ' ').replace(/\s+/g, ' ').trim();
  if (!s || norm(s) === nb) return null;
  if (/^(الفصل|فصل|الجزء|جزء|الحلقة|حلقة|الأول|الثاني|الثالث|الرابع|الخامس|السادس|الأخير|كامل|كاملة|part|chapter|track|cd|audio)?\s*[\d\u0660-\u0669]*$/i.test(s)) return null;
  return s;
}

// ---- Internet Archive ----
// langFilter: only for curated rows; Arabic uploads rarely set language metadata,
// so user search must NOT filter by language or it loses most Arabic novels
export async function iaSearch(q, { langFilter = false, max = 15 } = {}) {
  const lang = langFilter ? ' AND (language:ara OR language:Arabic)' : '';
  const url = `https://archive.org/advancedsearch.php?q=${encodeURIComponent(q + ' AND mediatype:audio' + lang)}` +
    `&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=year&fl[]=downloads&sort[]=downloads+desc&rows=${max}&output=json`;
  const d = await fetchJson(url, 12000);
  return (d.response?.docs || [])
    .map((x) => ({
      id: x.identifier,
      title: cleanIaTitle((Array.isArray(x.title) ? x.title[0] : x.title) || ''),
      creator: cleanIaCreator(Array.isArray(x.creator) ? x.creator[0] : x.creator || null),
      year: parseInt(x.year) || null,
      cover: null,
    }))
    .filter((x) => x.id && x.title);
}

export async function iaBook(id) {
  const d = await fetchJson(`https://archive.org/metadata/${encodeURIComponent(id)}`, 12000);
  const md = d.metadata || {};
  const first = (v) => (Array.isArray(v) ? v[0] : v) || null;
  const bookTitle = cleanIaTitle(first(md.title) || id);
  const files = (d.files || []).filter((f) => /\.(mp3|m4a|ogg)$/i.test(f.name || '') && !/(^|\/)\.__/.test(f.name || ''));
  const chapters = files.slice(0, 250).map((f, i) => ({
    n: i + 1,
    title: chapterTitle(f.title || (f.name || '').replace(/\.(mp3|m4a|ogg)$/i, ''), bookTitle),
    url: `https://archive.org/download/${id}/${String(f.name).split('/').map(encodeURIComponent).join('/')}`,
    secs: f.length ? Math.round(Number(f.length)) || null : null,
  }));
  return {
    title: bookTitle,
    author: cleanIaCreator(first(md.creator)),
    description: stripTags(first(md.description) || '').slice(0, 600),
    cover: null,
    language: first(md.language),
    chapters,
  };
}

// ---- Podcasts (iTunes lookup + RSS enclosures) ----
export async function podSearch(q, { country = 'US', max = 10 } = {}) {
  const target = `https://itunes.apple.com/search?term=${encodeURIComponent(q)}&media=podcast&entity=podcast&country=${country}&limit=${max}`;
  let d = null;
  try {
    d = await fetchJson(target, 10000);
  } catch {
    d = null;
  }
  if (!d || !Array.isArray(d.results)) {
    // Apple refuses some datacenter ranges (Cloudflare included): mirror through the jina reader
    try {
      const raw = await fetchText(`https://r.jina.ai/${target}`, 14000);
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
      id: r.feedUrl,
      title: r.collectionName,
      author: r.artistName || null,
      cover: r.artworkUrl600 || r.artworkUrl100 || null,
    }));
}

const cdata = (s) => (s ? s.replace(/^<!\[CDATA\[/, '').replace(/\]\]>$/, '').trim() : s);

export function parseFeedXml(xml) {
  const pick = (s, re) => re.exec(s)?.[1]?.trim() || null;
  const chanTitle = cdata(pick(xml, /<title>([\s\S]*?)<\/title>/));
  const chanImg = pick(xml, /<itunes:image[^>]+href="([^"]+)"/) || pick(xml, /<image>[\s\S]*?<url>([^<]+)<\/url>/);
  const chapters = [];
  for (const m of xml.matchAll(/<item>([\s\S]*?)<\/item>/g)) {
    if (chapters.length >= 200) break;
    const b = m[1];
    const enc = /<enclosure[^>]+url="([^"]+)"/.exec(b)?.[1];
    if (!enc || !/^https:\/\//.test(decodeEntities(enc))) continue;
    chapters.push({ n: chapters.length + 1, title: cdata(pick(b, /<title>([\s\S]*?)<\/title>/)), url: decodeEntities(enc), secs: null });
  }
  if (!chapters.length) {
    // Atom: <entry> with <link rel="enclosure" href="...">
    for (const m of xml.matchAll(/<entry>([\s\S]*?)<\/entry>/g)) {
      if (chapters.length >= 200) break;
      const b = m[1];
      const enc = /<link[^>]+rel="enclosure"[^>]+href="([^"]+)"/.exec(b)?.[1]
        || /<link[^>]+href="([^"]+)"[^>]+rel="enclosure"/.exec(b)?.[1];
      const u = enc ? decodeEntities(enc) : null;
      if (!u || !/^https:\/\//.test(u)) continue;
      chapters.push({ n: chapters.length + 1, title: cdata(pick(b, /<title>([\s\S]*?)<\/title>/)), url: u, secs: null });
    }
  }
  return {
    title: chanTitle,
    author: cdata(pick(xml, /<itunes:author>([\s\S]*?)<\/itunes:author>/)) || null,
    description: stripTags(cdata(pick(xml, /<description>([\s\S]*?)<\/description>/) || '')).slice(0, 600),
    cover: chanImg,
    language: null,
    chapters,
  };
}

export async function podBook(feedUrl) {
  return parseFeedXml(await fetchText(feedUrl, 12000));
}

// ---- paste-a-link extraction (src=lnk) ----

// cover hosts the app's image proxy can load; anything else falls back to a generated cover
const COVER_OK = [
  /(^|\.)mzstatic\.com$/i, /(^|\.)archive\.org$/i, /(^|\.)librivox\.org$/i,
  /(^|\.)openlibrary\.org$/i, /(^|\.)cloudfront\.net$/i, /(^|\.)amazonaws\.com$/i,
  /(^|\.)googleusercontent\.com$/i, /(^|\.)rss\.com$/i, /(^|\.)libsyn\.com$/i,
  /(^|\.)buzzsprout\.com$/i, /(^|\.)podbean\.com$/i, /(^|\.)simplecastaudio\.com$/i,
  /(^|\.)megaphone\.fm$/i, /(^|\.)omnycontent\.com$/i, /(^|\.)acast\.com$/i,
  /(^|\.)transistor\.fm$/i, /(^|\.)captivate\.fm$/i, /(^|\.)ssl\.hwcdn\.net$/i,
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

/**
 * Turn a user-pasted link into a book:
 *  - direct audio file (by extension or content-type) -> one chapter
 *  - RSS/Atom podcast feed -> episodes as chapters
 *  - HTML page -> <audio>/<source>/og:audio/plain mp3 links as chapters
 * Throws Error('bad_link' | 'youtube_blocked' | 'no_audio' | 'fetch NNN').
 */
export async function lnkBook(pageUrl) {
  let target;
  try { target = new URL((pageUrl || '').trim()); } catch { throw new Error('bad_link'); }
  if (target.protocol === 'http:') target.protocol = 'https:';
  if (target.protocol !== 'https:') throw new Error('bad_link');
  const host = target.hostname.toLowerCase();
  if (/(^|\.)(youtube\.com|youtu\.be|youtube-nocookie\.com)$/.test(host)) throw new Error('youtube_blocked');

  // direct audio file by extension: headers only, never download the body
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
    } catch (e) { if (e.message === 'no_audio') throw e; /* HEAD unsupported: trust the extension */ }
    return {
      title: prettyName(target.href) || host, author: null, description: '', cover: null, language: null,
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
  // audio served without an audio-looking path
  if (ctype.startsWith('audio/')) {
    return {
      title: prettyName(res.url) || host, author: null, description: '', cover: null, language: null,
      chapters: [{ n: 1, title: null, url: res.url, secs: null }],
    };
  }
  const body = (await res.text()).slice(0, 2000000);

  // RSS / Atom feed
  if (ctype.includes('xml') || /^\s*<\?xml|^\s*<(rss|feed|rdf)\b/i.test(body)) {
    const b = parseFeedXml(body);
    if (!b.chapters.length) throw new Error('no_audio');
    b.cover = safeCover(b.cover);
    return b;
  }

  // HTML page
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
  // same recording in several formats (archive.org lists ogg + mp3): keep one, prefer mp3
  const EXT_RANK = { mp3: 0, m4a: 1, aac: 2, ogg: 3, opus: 4, wav: 5, flac: 6 };
  const byName = new Map();
  for (const u of found) {
    const key = prettyName(u) || u;
    const ext = (AUDIO_RE.exec(u)?.[1] || '').toLowerCase();
    const prev = byName.get(key);
    if (!prev || (EXT_RANK[ext] ?? 9) < (EXT_RANK[prev.ext] ?? 9)) byName.set(key, { u, ext });
  }
  const chapters = [...byName.values()].map((f, i) => ({ n: i + 1, title: prettyName(f.u), url: f.u, secs: null }));
  return {
    title: title || host, author: null, description: '', cover, language: null,
    chapters,
  };
}
