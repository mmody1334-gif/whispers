export async function onRequestGet() {
  const out = {};
  try {
    const r = await fetch('https://cdn.aseeralkotb.com/storage/media/264231/conversions/%D8%A3%D8%B1%D8%B6-%D8%B2%D9%8A%D9%83%D9%88%D9%84%D8%A7-132-250x375-webp.webp', { signal: AbortSignal.timeout(8000) });
    out.cdn = { status: r.status, type: r.headers.get('content-type'), len: r.headers.get('content-length') };
  } catch (e) { out.error = String(e); }
  return new Response(JSON.stringify(out), { headers: { 'Content-Type': 'application/json' } });
}
