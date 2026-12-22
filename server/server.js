import { WebSocketServer } from 'ws';
import { randomBytes } from 'node:crypto';
import { readFileSync, writeFileSync } from 'node:fs';

const STATS = 'https://raw.githubusercontent.com/GamerYTOG/nexosmp-stats/main/stats.json';
const online = new Map(); // kleingeschriebener Name -> Socket
let db = {}, clans = [];
try { db = JSON.parse(readFileSync('friends.json')); } catch {}
const user = n => db[n] ??= { friends: [], requests: [] };
const save = () => writeFileSync('friends.json', JSON.stringify(db));
const send = (ws, o) => ws?.send(JSON.stringify(o));
const info = (ws, text) => send(ws, { t: 'info', text });

async function loadClans() {
  try { clans = (await (await fetch(STATS)).json()).clanlist; } catch {}
}
loadClans(); setInterval(loadClans, 60_000);

function friends(n) {
  send(online.get(n), { t: 'friends', requests: user(n).requests,
    list: user(n).friends.map(f => ({ n: f, online: online.has(f) })) });
}

const wss = new WebSocketServer({ port: process.env.PORT || 8080, maxPayload: 2048 });
wss.on('connection', ws => {
  const nonce = randomBytes(20).toString('hex');
  let me, name, last = 0;
  send(ws, { t: 'hello', nonce });

  ws.on('message', async raw => {
    let m; try { m = JSON.parse(raw); } catch { return; }
    if (!me) {
      if (m?.t !== 'auth' || !/^\w{1,16}$/.test(m.name)) return;
      const r = await fetch(`https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${m.name}&serverId=${nonce}`).catch(() => null);
      if (r?.status !== 200) return ws.close();
      name = (await r.json()).name; me = name.toLowerCase();
      online.set(me, ws);
      friends(me); user(me).friends.forEach(friends);
      return;
    }
    const other = String(m.name ?? '').toLowerCase();
    if (m.t === 'chat') {
      const text = String(m.text ?? '').slice(0, 200).trim();
      if (!text || Date.now() - last < 1000) return;
      last = Date.now();
      let targets = [...online.keys()];
      if (m.ch === 'clan') {
        const clan = clans.find(c => c.members.some(x => x.name.toLowerCase() === me));
        if (!clan) return info(ws, 'Du bist in keinem Clan.');
        const members = clan.members.map(x => x.name.toLowerCase());
        targets = targets.filter(t => members.includes(t));
      }
      targets.forEach(t => send(online.get(t), { t: 'chat', ch: m.ch === 'clan' ? 'clan' : 'global', from: name, text }));
    } else if ((m.t === 'add' || m.t === 'remove') && /^\w{1,16}$/.test(other) && other !== me) {
      const a = user(me);
      if (m.t === 'remove') {
        const b = user(other);
        for (const [x, n] of [[a, other], [b, me]]) {
          x.friends = x.friends.filter(f => f !== n);
          x.requests = x.requests.filter(f => f !== n);
        }
      } else if (a.friends.includes(other)) {
        return info(ws, 'Ihr seid schon befreundet.');
      } else if (a.requests.includes(other)) {
        a.requests = a.requests.filter(f => f !== other);
        a.friends.push(other); user(other).friends.push(me);
      } else if (!online.has(other)) {
        return info(ws, 'Spieler ist nicht online oder hat den Mod nicht.');
      } else if (!user(other).requests.includes(me)) {
        user(other).requests.push(me);
        info(online.get(other), `${name} möchte dein Freund sein. Menü: M`);
        info(ws, 'Anfrage gesendet.');
      }
      save(); friends(me); friends(other);
    }
  });

  ws.on('close', () => {
    if (me && online.get(me) === ws) { online.delete(me); user(me).friends.forEach(friends); }
  });
});
