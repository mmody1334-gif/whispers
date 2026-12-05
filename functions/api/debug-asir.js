export async function onRequestGet() {
  const UA = 'Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36';
  const url = 'https://www.aseeralkotb.com/ar/search?q=' + encodeURIComponent('أرض زيكولا');
  const out = {};
  try {
    const r1 = await fetch(url, { signal: AbortSignal.timeout(8000), headers: { 'User-Agent': UA, Accept: 'text/html' } });
    const t1 = await r1.text();
    out.r1 = { status: r1.status, len: t1.length, head: t1.slice(0, 300) };
    const ck = t1.match(/AserElKotb=([a-f0-9]{16,})/);
    out.ck = ck ? ck[1] : null;
    if (ck) {
      const r2 = await fetch(url, { signal: AbortSignal.timeout(8000), headers: { 'User-Agent': UA, Accept: 'text/html', Cookie: `AserElKotb=${ck[1]}` } });
      const t2 = await r2.text();
      out.r2 = { status: r2.status, len: t2.length, hasCards: t2.includes('storage/media') };
    }
  } catch (e) { out.error = String(e); }
  return new Response(JSON.stringify(out, null, 2), { headers: { 'Content-Type': 'application/json' } });
}
