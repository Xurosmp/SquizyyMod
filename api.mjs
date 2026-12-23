import { getStore } from '@netlify/blobs';
import { randomBytes } from 'node:crypto';
import { clean, check, softenCaps } from '../lib/automod.mjs';

export const config = { path: '/api', rateLimit: { windowLimit: 90, windowSize: 60, aggregateBy: ['ip', 'domain'] } };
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
    const text = clean(m.text);
    const clan = m.ch === 'clan' ? await clanOf(me) : null;
    if (m.ch === 'clan' && !clan) return reply({ info: 'Du bist in keinem Clan.' });
    if (!text) return reply({});
    const mute = await get(`mute/${me}`);
    if (mute && mute.until > now) return reply({ info: `Du bist noch ${Math.ceil((mute.until - now) / 60000)} Min. stummgeschaltet.` });

    const state = (await get(`chat/${me}`)) ?? { times: [], strikes: [], last: '', at: 0 };
    if (now - state.at < 1000) return reply({ info: 'Nicht so schnell.' });
    state.times = state.times.filter(t => now - t < 15_000);
    if (state.last === text.toLowerCase() && now - state.at < 30_000) return reply({ info: 'Bitte nicht wiederholen.' });
    const reason = state.times.length >= 5 ? 'Spam ist nicht erlaubt.' : check(text, (await get('badwords')) ?? []);
    state.times.push(now);
    state.at = now;
    state.last = text.toLowerCase();
    if (reason) {
      // 3 Verstöße in 10 Minuten = 10 Minuten stumm.
      state.strikes = [...state.strikes.filter(t => now - t < 600_000), now];
      const muted = state.strikes.length >= 3;
      if (muted) { await db.setJSON(`mute/${me}`, { until: now + 600_000 }); state.strikes = []; }
      await db.setJSON(`chat/${me}`, state);
      return reply({ info: `AutoMod: ${reason}${muted ? ' Du bist 10 Minuten stumm.' : ''}` });
    }
    await db.setJSON(`chat/${me}`, state);
    await db.setJSON(`msg/${now}-${random().slice(0, 6)}`, { from: name, text: softenCaps(text), clan });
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
