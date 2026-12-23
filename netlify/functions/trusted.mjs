import { getStore } from '@netlify/blobs';
import { createHash, timingSafeEqual } from 'node:crypto';

// Gegen Passwort-Raten: höchstens 20 Anfragen pro Minute und IP.
export const config = { path: '/trusted', rateLimit: { windowLimit: 20, windowSize: 60, aggregateBy: ['ip', 'domain'] } };
const hash = s => createHash('sha256').update(String(s)).digest();

export default async req => {
  const db = getStore({ name: 'squizyy', consistency: 'strong' });
  let names = (await db.get('trusted', { type: 'json' })) ?? [];
  if (req.method === 'GET') return Response.json(names, { headers: { 'Netlify-CDN-Cache-Control': 'public, max-age=60' } });
  if (req.method !== 'POST') return new Response('', { status: 405 });

  let m; try { m = await req.json(); } catch { return new Response('', { status: 400 }); }
  const key = process.env.ADMIN_KEY;
  if (!key) return Response.json({ error: 'ADMIN_KEY ist in Netlify noch nicht gesetzt.' }, { status: 500 });
  if (!timingSafeEqual(hash(m.key), hash(key))) return Response.json({ error: 'Falsches Passwort.' }, { status: 401 });

  if (m.action === 'add' || m.action === 'remove') {
    const name = String(m.name ?? '').trim();
    if (!/^\.?\w{1,16}$/.test(name)) return Response.json({ error: 'Ungültiger Name.' }, { status: 400 });
    names = names.filter(n => n.toLowerCase() !== name.toLowerCase());
    if (m.action === 'add') names.push(name);
    await db.setJSON('trusted', names);
  }
  return Response.json({ names });
};
