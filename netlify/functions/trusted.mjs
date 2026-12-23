import { getStore } from '@netlify/blobs';
import { createHash, timingSafeEqual } from 'node:crypto';

// Gegen Passwort-Raten: höchstens 20 Anfragen pro Minute und IP.
export const config = { path: '/trusted', rateLimit: { windowLimit: 20, windowSize: 60, aggregateBy: ['ip', 'domain'] } };
const hash = s => createHash('sha256').update(String(s)).digest();

export default async req => {
  const db = getStore({ name: 'squizyy', consistency: 'strong' });
  const RANKS = ['trusted', 'vip', 'mod', 'admin', 'owner', 'media'];
  let ranks = await db.get('ranks', { type: 'json' });
  // Alte TRUSTED-Liste übernehmen.
  ranks ??= Object.fromEntries(((await db.get('trusted', { type: 'json' })) ?? []).map(n => [n, 'trusted']));
  if (req.method === 'GET') return Response.json(ranks, { headers: { 'Netlify-CDN-Cache-Control': 'public, max-age=60' } });
  if (req.method !== 'POST') return new Response('', { status: 405 });

  let m; try { m = await req.json(); } catch { return new Response('', { status: 400 }); }
  const key = process.env.ADMIN_KEY;
  if (!key) return Response.json({ error: 'ADMIN_KEY ist in Netlify noch nicht gesetzt.' }, { status: 500 });
  if (!timingSafeEqual(hash(m.key), hash(key))) return Response.json({ error: 'Falsches Passwort.' }, { status: 401 });

  if (['mute', 'unmute', 'addword', 'delword'].includes(m.action)) {
    const value = String(m.name ?? '').trim().toLowerCase();
    if (!/^\.?[\wäöüß]{2,30}$/.test(value)) return Response.json({ error: 'Ungültige Eingabe.' }, { status: 400 });
    let msg;
    if (m.action === 'mute') {
      const minutes = Math.min(Math.max(Number(m.minutes) || 60, 1), 525600);
      await db.setJSON(`mute/${value}`, { until: Date.now() + minutes * 60_000 });
      msg = `${value} ist ${minutes} Min. stumm.`;
    } else if (m.action === 'unmute') {
      await db.delete(`mute/${value}`);
      msg = `${value} darf wieder schreiben.`;
    } else {
      let words = ((await db.get('badwords', { type: 'json' })) ?? []).filter(w => w !== value);
      if (m.action === 'addword') words.push(value);
      await db.setJSON('badwords', words);
      msg = 'Eigene Wörter: ' + (words.join(', ') || 'keine');
    }
    return Response.json({ ranks, msg });
  }

  if (m.action === 'add' || m.action === 'remove') {
    const name = String(m.name ?? '').trim();
    if (!/^\.?\w{1,16}$/.test(name)) return Response.json({ error: 'Ungültiger Name.' }, { status: 400 });
    ranks = Object.fromEntries(Object.entries(ranks).filter(([n]) => n.toLowerCase() !== name.toLowerCase()));
    if (m.action === 'add') {
      if (!RANKS.includes(m.rank)) return Response.json({ error: 'Unbekannter Rang.' }, { status: 400 });
      ranks[name] = m.rank;
    }
    await db.setJSON('ranks', ranks);
  }
  return Response.json({ ranks });
};
