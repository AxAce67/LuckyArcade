// Shared helpers for the bot checks.
import mineflayer from 'mineflayer';
import fs from 'node:fs';

const PORT = Number(process.env.PORT || 25670);
const CMDS = process.env.CMDS;
const VERSION = process.env.BOT_VERSION || '1.21.1';
export const SET_MONEY = process.env.SET_MONEY || 'ballast set {player} {amount}';
export const wait = ms => new Promise(r => setTimeout(r, ms));
export const say = c => fs.appendFileSync(CMDS, c + '\n');
let failed = 0;
export const check = (ok, what) => { console.log(`${ok ? 'ok  ' : 'FAIL'} ${what}`); if (!ok) failed++; };
export const failures = () => failed;

export const flatText = n => {
  if (n == null || typeof n !== 'object') return '';
  if (n.type === 'string') return n.value;
  if (n.type === 'compound') return flatText(n.value.text) + flatText(n.value.extra);
  if (n.type === 'list') return n.value.value.map(v => flatText({ type: n.value.type, value: v })).join('');
  return Object.values(n).map(flatText).join('');
};
export const join = name => new Promise((ok, fail) => {
  const b = mineflayer.createBot({ host: '127.0.0.1', port: PORT, username: name, version: VERSION, auth: 'offline' });
  b.lines = [];
  // Chat comes with the arcade's mark ("[Arcade] ") or a list bar (" ┃ "); tests match what follows it.
  b.on('message', m => { const r = m.toString(); const t = r.replace(/^\[(Arcade|ゲーセン)\] /, '').replace(/^ ┃ /, ''); if (t.trim()) { b.lines.push(t); console.log(`  [${name}] ${r}`); } });
  b._client.on('action_bar', p => { const t = flatText(p.text); b.lines.push('[bar] ' + t); console.log(`  [${name} action bar] ${t}`); });
  b.once('spawn', async () => { await wait(500); ok(b); });
  b.once('kicked', r => fail(new Error('kicked ' + JSON.stringify(r))));
});
export const waitLine = async (b, re, ms = 5000) => {
  for (let t = 0; t < ms; t += 100) {
    const i = b.lines.findIndex(l => re.test(l));
    if (i >= 0) return b.lines.splice(0, i + 1).pop();
    await wait(100);
  }
  return null;
};
export const number = s => Number(String(s).replace(/[^0-9]/g, ''));
export const tickets = async b => { b.lines = []; b.chat('/arcade tickets'); const l = await waitLine(b, /^(Tickets|チケット)/); return l ? number(l.match(/[0-9][0-9,]*/)?.[0] ?? '') : NaN; };
/** The machine's interaction boxes near a point. */
export const clicks = (b, near, r = 4) => Object.values(b.entities).filter(e => e.name === 'interaction' && e.position.distanceTo(near) < r);
/** Places a machine on the block {@code ahead} blocks north of the bot (which faces north), facing the bot. */
export const place = async (b, kind, ahead = 3) => {
  // The server may still be catching up after a teleport: look again and retry a few times.
  for (let i = 0; i < 5; i++) {
    const p = b.entity.position.floored();
    await b.lookAt(p.offset(0.5, -0.5, -ahead + 0.5), true);
    await wait(600);
    b.lines = [];
    b.chat(`/arcade place ${kind}`);
    const l = await waitLine(b, /placed|置きました|Look at the floor|overlap/, 3000);
    if (l && /placed|置きました/.test(l)) return l;
    await wait(1000);
  }
  return null;
};
export const balance = async b => { b.lines = []; b.chat('/bal'); const l = await waitLine(b, /(Balance|所持金).*¥[0-9,]+/); return l ? number(l.match(/¥[0-9,]+/)?.[0] ?? '') : NaN; };
