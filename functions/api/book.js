// GET /api/book?src=ga&id=<slug>  |  ?src=lv&id=<librivox-id>
// Unified book details with playable chapters.
import { json, err, stripTags, gaBook, lvBook } from './_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, OPTIONS', 'Access-Control-Allow-Headers': 'Range, Content-Type' } });
}

export async function onRequestGet({ request }) {
  const url = new URL(request.url);
  const src = url.searchParams.get('src');
  const id = (url.searchParams.get('id') || '').trim();
  if (!id || !['ga', 'lv'].includes(src)) return err('bad src or id', 400);

  try {
    if (src === 'ga') {
      const b = await gaBook(id);
      if (!b.chapters.length) return err('no audio found for this book', 404);
      return json({
        id, source: 'ga', title: b.title, author: b.author, narrator: null,
        description: b.description, cover: b.cover, language: 'en',
        totalSecs: null, chapters: b.chapters,
      });
    }
    const { book: b, chapters } = await lvBook(id);
    const author = b.authors?.[0] ? `${b.authors[0].first_name || ''} ${b.authors[0].last_name || ''}`.trim() : null;
    return json({
      id, source: 'lv', title: b.title, author, narrator: null,
      description: stripTags(b.description || ''),
      cover: b.coverart_jpg || b.coverart_thumbnail || null,
      language: (b.language || '').toLowerCase() || null,
      totalSecs: parseInt(b.totaltimesecs) || null,
      chapters,
    });
  } catch (e) {
    return err(String(e.message || e), 502);
  }
}
