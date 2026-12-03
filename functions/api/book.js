// GET /api/book?src=ga|lv|ia|pod|lnk&id=<id>  (lnk: id is the pasted URL itself)
// Unified book details with playable chapters.
import { json, err, stripTags, gaBook, lvBook, iaBook, podBook, lnkBook } from './_shared.js';

export async function onRequestOptions() {
  return new Response(null, { status: 204, headers: { 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Methods': 'GET, OPTIONS', 'Access-Control-Allow-Headers': 'Range, Content-Type' } });
}

export async function onRequestGet({ request }) {
  const url = new URL(request.url);
  const src = url.searchParams.get('src');
  const id = (url.searchParams.get('id') || '').trim();
  if (!id || !['ga', 'lv', 'ia', 'pod', 'lnk'].includes(src)) return err('bad src or id', 400);

  try {
    if (src === 'lnk') {
      try {
        const b = await lnkBook(id);
        if (!b.chapters.length) return err('no_audio', 404);
        return json({ id, source: 'lnk', title: b.title, author: b.author, narrator: null, description: b.description, cover: b.cover, language: b.language, totalSecs: null, chapters: b.chapters }, 200, { 'Cache-Control': 'public, max-age=60' });
      } catch (e) {
        const m = String(e.message || e);
        if (m === 'bad_link') return err('bad_link', 400);
        if (m === 'youtube_blocked') return err('youtube_blocked', 422);
        if (m === 'no_audio') return err('no_audio', 404);
        return err(m, 502);
      }
    }
    if (src === 'ia') {
      const b = await iaBook(id);
      if (!b.chapters.length) return err('no audio found for this book', 404);
      return json({ id, source: 'ia', title: b.title, author: b.author, narrator: null, description: b.description, cover: b.cover, language: b.language, totalSecs: null, chapters: b.chapters });
    }
    if (src === 'pod') {
      const b = await podBook(id);
      if (!b.chapters.length) return err('no episodes found for this podcast', 404);
      return json({ id, source: 'pod', title: b.title, author: b.author, narrator: null, description: b.description, cover: b.cover, language: b.language, totalSecs: null, chapters: b.chapters });
    }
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
