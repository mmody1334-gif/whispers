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
  return s.replace(/&(#\d+|[a-zA-Z]+);/g, (m, e) => ENTITIES[e] ?? m);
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

// ---- Internet Archive ----
export async function iaSearch(q, { arabic = false, max = 15 } = {}) {
  const lang = arabic ? ' AND (language:ara OR language:Arabic)' : '';
  const url = `https://archive.org/advancedsearch.php?q=${encodeURIComponent(q + ' AND mediatype:audio' + lang)}` +
    `&fl[]=identifier&fl[]=title&fl[]=creator&fl[]=year&fl[]=downloads&sort[]=downloads+desc&rows=${max}&output=json`;
  const d = await fetchJson(url, 12000);
  return (d.response?.docs || [])
    .map((x) => ({
      id: x.identifier,
      title: Array.isArray(x.title) ? x.title[0] : x.title,
      creator: Array.isArray(x.creator) ? x.creator[0] : x.creator || null,
      year: parseInt(x.year) || null,
      cover: `https://archive.org/services/img/${x.identifier}`,
    }))
    .filter((x) => x.id && x.title);
}

export async function iaBook(id) {
  const d = await fetchJson(`https://archive.org/metadata/${encodeURIComponent(id)}`, 12000);
  const md = d.metadata || {};
  const files = (d.files || []).filter((f) => /\.(mp3|m4a|ogg)$/i.test(f.name || '') && !/(^|\/)\.__/.test(f.name || ''));
  const chapters = files.slice(0, 250).map((f, i) => ({
    n: i + 1,
    title: f.title || (f.name || '').replace(/\.(mp3|m4a|ogg)$/i, ''),
    url: `https://archive.org/download/${id}/${String(f.name).split('/').map(encodeURIComponent).join('/')}`,
    secs: f.length ? Math.round(Number(f.length)) || null : null,
  }));
  const first = (v) => (Array.isArray(v) ? v[0] : v) || null;
  return {
    title: first(md.title) || id,
    author: first(md.creator),
    description: stripTags(first(md.description) || '').slice(0, 600),
    cover: `https://archive.org/services/img/${id}`,
    language: first(md.language),
    chapters,
  };
}

// ---- YouTube (Innertube, public client) ----
const YT_KEY = 'AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8'; // YouTube's own public Android-app key
const YT_CLIENTS = [
  { clientName: 'ANDROID', clientVersion: '19.09.37', androidSdkVersion: 30 },
  { clientName: 'IOS', clientVersion: '19.09.3', deviceModel: 'iPhone16,2' },
];
const YT_UA = 'com.google.android.youtube/19.09.37 (Linux; U; Android 11) gzip';

function findAll(obj, key, out = []) {
  if (Array.isArray(obj)) {
    for (const v of obj) findAll(v, key, out);
  } else if (obj && typeof obj === 'object') {
    if (obj[key] && typeof obj[key] === 'object') out.push(obj[key]);
    for (const v of Object.values(obj)) if (v && typeof v === 'object') findAll(v, key, out);
  }
  return out;
}

function ytDurationSecs(text) {
  if (!text) return null;
  const parts = text.replace(/[^\d:]/g, '').split(':').map((p) => parseInt(p) || 0);
  return parts.reduce((a, p) => a * 60 + p, 0) || null;
}

async function ytPost(endpoint, client, payload) {
  const res = await fetch(`https://www.youtube.com/youtubei/v1/${endpoint}?key=${YT_KEY}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'User-Agent': YT_UA },
    body: JSON.stringify({ context: { client: { ...client, hl: 'ar' } }, ...payload }),
    signal: AbortSignal.timeout(10000),
  });
  if (!res.ok) throw new Error(`yt ${res.status}`);
  return res.json();
}

export async function ytSearch(q, max = 12) {
  for (const client of YT_CLIENTS) {
    try {
      const d = await ytPost('search', client, { query: q });
      const vids = findAll(d, 'videoRenderer')
        .map((v) => {
          const thumbs = v.thumbnail?.thumbnails || [];
          return {
            id: v.videoId,
            title: (v.title?.runs || []).map((r) => r.text).join('') || null,
            author: v.ownerText?.runs?.[0]?.text || null,
            secs: ytDurationSecs(v.lengthText?.simpleText),
            cover: thumbs.length ? thumbs[thumbs.length - 1].url : `https://i.ytimg.com/vi/${v.videoId}/hqdefault.jpg`,
          };
        })
        // audiobook uploads are long; keep unknown durations too
        .filter((v) => v.id && v.title && (v.secs == null || v.secs >= 480));
      if (vids.length) return vids.slice(0, max);
    } catch {}
  }
  return [];
}

export async function ytBook(id) {
  for (const client of YT_CLIENTS) {
    try {
      const d = await ytPost('player', client, { videoId: id, contentCheckOk: true, racyCheckOk: true });
      const vd = d.videoDetails || {};
      const formats = (d.streamingData?.adaptiveFormats || []).filter((f) => (f.mimeType || '').startsWith('audio/') && f.url);
      if (!formats.length) continue;
      formats.sort((a, b) => (b.averageBitrate || b.bitrate || 0) - (a.averageBitrate || a.bitrate || 0));
      const pick = formats.find((f) => (f.mimeType || '').includes('mp4')) || formats[0];
      const thumbs = vd.thumbnail?.thumbnails || [];
      return {
        title: vd.title || id,
        author: vd.author || null,
        description: (vd.shortDescription || '').slice(0, 600),
        cover: thumbs.length ? thumbs[thumbs.length - 1].url : `https://i.ytimg.com/vi/${id}/hqdefault.jpg`,
        language: null,
        chapters: [{ n: 1, title: vd.title || null, url: pick.url, secs: vd.lengthSeconds ? parseInt(vd.lengthSeconds) : null }],
      };
    } catch {}
  }
  throw new Error('youtube playback unavailable for this video');
}

// ---- Podcasts (iTunes lookup + RSS enclosures) ----
export async function podSearch(q, { country = 'US', max = 10 } = {}) {
  const d = await fetchJson(
    `https://itunes.apple.com/search?term=${encodeURIComponent(q)}&media=podcast&entity=podcast&country=${country}&limit=${max}`,
    10000
  );
  return (d.results || [])
    .filter((r) => r.feedUrl)
    .map((r) => ({
      id: r.feedUrl,
      title: r.collectionName,
      author: r.artistName || null,
      cover: r.artworkUrl600 || r.artworkUrl100 || null,
    }));
}

const cdata = (s) => (s ? s.replace(/^<!\[CDATA\[/, '').replace(/\]\]>$/, '').trim() : s);

export async function podBook(feedUrl) {
  const xml = await fetchText(feedUrl, 12000);
  const pick = (s, re) => re.exec(s)?.[1]?.trim() || null;
  const chanTitle = cdata(pick(xml, /<title>([\s\S]*?)<\/title>/));
  const chanImg = pick(xml, /<itunes:image[^>]+href="([^"]+)"/) || pick(xml, /<image>[\s\S]*?<url>([^<]+)<\/url>/);
  const chapters = [];
  for (const m of xml.matchAll(/<item>([\s\S]*?)<\/item>/g)) {
    if (chapters.length >= 200) break;
    const b = m[1];
    const enc = /<enclosure[^>]+url="([^"]+)"/.exec(b)?.[1];
    if (!enc || !/^https:\/\//.test(enc)) continue;
    chapters.push({ n: chapters.length + 1, title: cdata(pick(b, /<title>([\s\S]*?)<\/title>/)), url: decodeEntities(enc), secs: null });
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
