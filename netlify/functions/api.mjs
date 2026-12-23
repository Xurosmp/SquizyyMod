import { getStore } from '@netlify/blobs';
import { randomBytes } from 'node:crypto';

export const config = { path: '/api' };
const STATS = 'https://raw.githubusercontent.com/GamerYTOG/nexosmp-stats/main/stats.json';
let clans = [], clansAt = 0;

async function clanOf(me) {
  if (Date.now() - clansAt > 60_000) {
    try { clans = (await (await fetch(STATS)).json()).clanlist; clansAt = Date.now(); } catch {}
  }
  return clans.find(c => c.members.some(x => x.name.toLowerCase() === me))?.name;
}
const reply = (o, status = 200) => Response.json(o, { status });
const random = () => randomBytes(20).toString('hex');

export default async req => {
  if (req.method !== 'POST') return reply({ error: 'POST' }, 405);
  let m; try { m = JSON.parse((await req.text()).slice(0, 2000)); } catch { return reply({ error: 'json' }, 400); }
  const db = getStore({ name: 'squizyy', consistency: 'strong' });
  const get = key => db.get(key, { type: 'json' });
  const keys = async prefix => (await db.list({ prefix })).blobs.map(b => b.key);
  const now = Date.now();

  if (m.t === 'hello') {
    const nonce = random();
    await db.setJSON(`nonce/${nonce}`, { until: now + 60_000 });
    return reply({ nonce });
  }
  if (m.t === 'auth') {
    if (!/^\w{1,16}$/.test(m.name) || !/^[0-9a-f]{40}$/.test(m.nonce)) return reply({ error: 'input' }, 400);
    const n = await get(`nonce/${m.nonce}`);
    if (!n || n.until < now) return reply({ error: 'nonce' }, 401);
    await db.delete(`nonce/${m.nonce}`);
    const r = await fetch(`https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${m.name}&serverId=${m.nonce}`);
    if (r.status !== 200) return reply({ error: 'mojang' }, 401);
    const token = random();
    await db.setJSON(`session/${token}`, { name: (await r.json()).name, until: now + 86_400_000 });
    return reply({ token, now });
  }

  if (!/^[0-9a-f]{40}$/.test(m.token)) return reply({ error: 'token' }, 401);
  const session = await get(`session/${m.token}`);
  if (!session || session.until < now) return reply({ error: 'token' }, 401);
  const name = session.name, me = name.toLowerCase();
  const other = String(m.name ?? '').toLowerCase();
  const valid = /^\w{1,16}$/.test(other) && other !== me;

  if (m.t === 'chat') {
    const text = String(m.text ?? '').slice(0, 200).trim();
    const clan = m.ch === 'clan' ? await clanOf(me) : null;
    if (m.ch === 'clan' && !clan) return reply({ info: 'Du bist in keinem Clan.' });
    const last = await get(`last/${me}`);
    if (!text || (last && now - last.at < 1000)) return reply({});
    await db.setJSON(`last/${me}`, { at: now });
    await db.setJSON(`msg/${now}-${random().slice(0, 6)}`, { from: name, text, clan });
    const old = (await keys('msg/')).filter(k => Number(k.slice(4, 17)) < now - 120_000);
    await Promise.all(old.map(k => db.delete(k)));
    return reply({});
  }
  // Jede Richtung ist ein eigener Eintrag: friend/a/b heißt "a will mit b befreundet sein".
  if (m.t === 'add' && valid) {
    if (!(await get(`online/${other}`))) return reply({ info: 'Spieler hat den Mod noch nie benutzt.' });
    await db.setJSON(`friend/${me}/${other}`, {});
    return reply({ info: 'Gespeichert.' });
  }
  if (m.t === 'remove' && valid) {
    await db.delete(`friend/${me}/${other}`);
    await db.delete(`friend/${other}/${me}`);
    return reply({ info: 'Entfernt.' });
  }

  // poll
  await db.setJSON(`online/${me}`, { at: now });
  const myClan = await clanOf(me);
  const since = Math.max(Number(m.since) || now, now - 60_000) - 2000;
  const fresh = (await keys('msg/')).filter(k => Number(k.slice(4, 17)) > since).sort();
  const messages = (await Promise.all(fresh.map(async id => ({ id, ...await get(id) }))))
    .filter(x => x.text && (!x.clan || x.clan === myClan));
  const all = await keys('friend/');
  const mine = all.filter(k => k.split('/')[1] === me).map(k => k.split('/')[2]);
  const asking = all.filter(k => k.split('/')[2] === me).map(k => k.split('/')[1]);
  const friends = await Promise.all(mine.filter(f => asking.includes(f)).map(async f =>
    ({ n: f, online: now - ((await get(`online/${f}`))?.at ?? 0) < 30_000 })));
  return reply({ now, messages, friends, requests: asking.filter(f => !mine.includes(f)) });
};
