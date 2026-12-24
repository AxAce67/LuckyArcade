// Plays the machines arcade.mjs and retro.mjs don't, once each: a click pays and starts, clicking on plays it to its
// end, and the tickets it says it gave are there.
import { join, wait, say, check, failures, waitLine, clicks, place, tickets, balance, number, SET_MONEY } from './lib.mjs';
import { Vec3 } from 'vec3';

const a = await join('Player1');
say('op Player1');
say('gamemode creative Player1');
say(SET_MONEY.replace('{player}', 'Player1').replace('{amount}', '100000'));
await wait(1000);

// kind, what its start says, what its end says, how it is played, and for how long at most.
const attack = (e) => a.attack(e);
const use = (e) => a.activateEntity(e);
// The bot's own click always says that it isn't sneaking.
const useSneaking = (e) => a._client.write('use_entity', { target: e.id, mouse: 0, hand: a.supportFeature('attackUsesOwnPacket') ? 'main_hand' : 0, sneaking: true, location: new Vec3(0, 0, 0) });
const MACHINES = [
  ['stacker', /^Stack Up!/, /^Stack Up \d+ points/, use, 60],
  ['punch', /^Punching Machine!/, /^Punching Machine [\d,]+ points/, attack, 40],
  ['hammer', /^Hammer!/, /^Hammer \d+ points/, use, 40],
  ['gacha', null, /^Capsule \w+/, null, 15],
  ['basket', /^Basketball!/, /^Basketball \d+ points/, 'throw', 60],
  ['pusher', /^Medal Pusher!/, /^Medal Pusher \d+ points/, 'pusher', 40],
  ['hockey', /^(Waiting for a rival|Air Hockey!)/, /^Air Hockey \d+ points/, 'hockey', 200],
];
const only = process.env.ONLY?.split(' ');
let x = 130;
for (const [kind, starts, ends, how, most] of MACHINES.filter(m => !only || only.includes(m[0]))) {
  x += 10;
  say(`tp Player1 ${x}.5 -60 -59.5 180 0`);
  await wait(1500);
  const at = a.entity.position.clone();
  if (!await place(a, kind)) { check(false, `${kind} placed`); continue; }
  await wait(1000);
  const base = new Vec3(at.x, -60, at.z - 3);
  const near = () => clicks(a, base, 4).sort((p, q) => p.position.distanceTo(a.entity.position) - q.position.distanceTo(a.entity.position));
  check(near().length > 0, `${kind} placed, with ${near().length} click spots`);
  const had = await tickets(a), money = await balance(a);
  a.lines = [];
  use(near()[0]);
  if (starts) check(!!await waitLine(a, starts, 3000), `${kind} started`);
  if (how === 'hockey') { await wait(500); use(near()[0]); check(!!await waitLine(a, /^Air Hockey!/, 3000), 'hockey against the machine'); }
  let line = null;
  for (let t = 0; !line && t < most * 1000; t += 500) {
    if (how === 'throw') { await a.lookAt(base.offset(0, 2.6, -2.5), true); a.swingArm(); }
    else if (how === 'pusher') {
      if (t < 8000) use(near()[0]);
      else useSneaking(near()[0]);
    } else if (how === 'hockey') await a.lookAt(base.offset(Math.sin(t / 700) * 0.3, 0.8, 0.6), true);
    else if (how) for (const e of near().slice(0, 3)) how(e);
    line = await waitLine(a, ends, 500);
  }
  check(!!line, `${kind} ended: ${line}`);
  await wait(300);
  const now = await tickets(a), won = line ? number(line.match(/\+([\d,]+) tickets/)?.[1] ?? '') : NaN;
  check(now === had + won, `${kind} tickets ${had} -> ${now} (+${won})`);
  check(await balance(a) < money, `${kind} was paid for`);
  await wait(1000);
  await a.lookAt(base.offset(0, 0.7, 0), true);
  a.lines = [];
  a.chat('/arcade remove');
  check(!!await waitLine(a, /removed/i, 3000), `${kind} removed`);
}
a.quit();
console.log(failures() === 0 ? 'all checks passed' : `${failures()} checks failed`);
process.exit(failures() === 0 ? 0 : 1);
