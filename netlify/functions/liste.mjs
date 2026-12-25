import { getStore } from '@netlify/blobs';

// Bewahrt geteilte Listen 30 Tage auf. Hier kommt nur verschlüsselter Text an:
// Der Schlüssel steht im Link hinter dem # und wird nie an den Server geschickt.
const DAYS = 30 * 864e5;
const head = { 'access-control-allow-origin': '*', 'cache-control': 'no-store', 'content-type': 'text/plain; charset=utf-8' };
const say = (status, text = '') => new Response(text, { status, headers: head });

export default async req => {
  const store = getStore({ name: 'listen', consistency: 'strong' });
  if (req.method === 'POST') {
    const body = await req.text();
    const m = body.length <= 200_000 && body.match(/^([0-9a-f]{32})\.([\w-]{20,})$/);
    if (!m) return say(400);
    const { modified } = await store.set(m[1], m[2], { onlyIfNew: true, metadata: { at: Date.now() } });
    return say(modified ? 201 : 409);
  }
  if (req.method === 'GET') {
    const id = new URL(req.url).searchParams.get('id') || '';
    if (!/^[0-9a-f]{32}$/.test(id)) return say(400);
    const x = await store.getWithMetadata(id);
    return x && Date.now() - x.metadata.at < DAYS ? say(200, x.data) : say(404);
  }
  return say(405);
};

export const config = { path: '/api/liste', rateLimit: { windowLimit: 30, windowSize: 60, aggregateBy: ['ip', 'domain'] } };
