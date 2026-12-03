// GET /api/stream?u=<encoded-audio-or-image-url>
// Whitelisted proxy: forwards Range headers for seeking; blocks open-proxy abuse.

const ALLOWED = [
  /(^|\.)ipaudio\.club$/i,
  /(^|\.)goldenaudiobooks\.com$/i,
  /(^|\.)archive\.org$/i,
  /(^|\.)librivox\.org$/i,
  /(^|\.)covers\.openlibrary\.org$/i,
  /(^|\.)openlibrary\.org$/i,
  // Arabic audiobook providers
  /(^|\.)makhzan\.nuqayah\.org$/i,
  /(^|\.)rawy\.net$/i,
  /(^|\.)islamhouse\.com$/i,
  // Podcast directories & artwork CDNs
  /(^|\.)mzstatic\.com$/i,
  /(^|\.)fyyd\.de$/i,
  /(^|\.)googleusercontent\.com$/i,
  /(^|\.)squarespace-cdn\.com$/i,
  /(^|\.)wp\.com$/i,
  // Major podcast CDNs (RSS enclosures)
  /(^|\.)anchor\.fm$/i,
  /(^|\.)megaphone\.fm$/i,
  /(^|\.)pdst\.fm$/i,
  /(^|\.)simplecastaudio\.com$/i,
  /(^|\.)simplecast\.com$/i,
  /(^|\.)buzzsprout\.com$/i,
  /(^|\.)libsyn\.com$/i,
  /(^|\.)libsynpro\.com$/i,
  /(^|\.)podbean\.com$/i,
  /(^|\.)spreaker\.com$/i,
  /(^|\.)soundcloud\.com$/i,
  /(^|\.)sndcdn\.com$/i,
  /(^|\.)feedburner\.com$/i,
  /(^|\.)transistor\.fm$/i,
  /(^|\.)captivate\.fm$/i,
  /(^|\.)audioboom\.com$/i,
  /(^|\.)acast\.com$/i,
  /(^|\.)omnycontent\.com$/i,
  /(^|\.)omny\.fm$/i,
  /(^|\.)cloudfront\.net$/i,
  /(^|\.)amazonaws\.com$/i,
  /(^|\.)podtrac\.com$/i,
  /(^|\.)veritonic\.com$/i,
  /(^|\.)art19\.com$/i,
  /(^|\.)rss\.com$/i,
  /(^|\.)castbox\.fm$/i,
  /(^|\.)redcircle\.com$/i,
  /(^|\.)castos\.com$/i,
  /(^|\.)podeo\.co$/i,
  /(^|\.)podomatic\.com$/i,
  /(^|\.)mp3quran\.net$/i,
  /(^|\.)podcorn\.com$/i,
  /(^|\.)chrt\.fm$/i,
  /(^|\.)chtbl\.com$/i,
  /(^|\.)pippa\.io$/i,
  /(^|\.)op3\.dev$/i,
  /(^|\.)podscribe\.com$/i,
  /(^|\.)swap\.fm$/i,
  /(^|\.)blubrry\.(com|net)$/i,
  /(^|\.)fireside\.fm$/i,
  /(^|\.)pinecast\.co$/i,
  /(^|\.)podigee\.io$/i,
  /(^|\.)substack\.com$/i,
  /(^|\.)substackcdn\.com$/i,
  /(^|\.)arttrk\.com$/i,
  /(^|\.)feedpress\.(it|me)$/i,
  /(^|\.)podimo\.com$/i,
];

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, OPTIONS', 'Access-Control-Allow-Headers': 'Range, Content-Type', 'Access-Control-Expose-Headers': 'Content-Range, Content-Length, Accept-Ranges, Content-Type' } });
}

export async function onRequestGet({ request }) {
  const u = new URL(request.url).searchParams.get('u');
  if (!u) return new Response(JSON.stringify({ error: 'missing u' }), { status: 400, headers: { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' } });
  let target;
  try {
    target = new URL(u);
  } catch {
    return new Response(JSON.stringify({ error: 'bad url' }), { status: 400, headers: { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' } });
  }
  if (target.protocol !== 'https:' || !ALLOWED.some((re) => re.test(target.hostname))) {
    return new Response(JSON.stringify({ error: 'host not allowed' }), { status: 403, headers: { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' } });
  }

  const headers = {
    'User-Agent': 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36',
  };
  const range = request.headers.get('Range');
  if (range) headers.Range = range;

  let upstream;
  try {
    upstream = await fetch(target.toString(), { headers, redirect: 'follow', signal: AbortSignal.timeout(20000) });
  } catch (e) {
    return new Response(JSON.stringify({ error: 'upstream failed' }), { status: 502, headers: { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*' } });
  }

  const out = new Headers();
  for (const h of ['Content-Type', 'Content-Length', 'Content-Range', 'Accept-Ranges', 'ETag', 'Last-Modified']) {
    const v = upstream.headers.get(h);
    if (v) out.set(h, v);
  }
  out.set('Access-Control-Allow-Origin', '*');
  out.set('Access-Control-Expose-Headers', 'Content-Range, Content-Length, Accept-Ranges, Content-Type');
  out.set('Cache-Control', 'public, max-age=86400');
  return new Response(upstream.body, { status: upstream.status, headers: out });
}
