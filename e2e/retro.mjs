// Sits at the video game cabinet and plays it with the keys a player's game sends: W and S choose a game, Space starts
// it, W A S D play, sneaking twice stands up. Before Minecraft 1.21.3 the keys travel as a way to move, sent every tick.
import { join, wait, say, check, failures, waitLine, clicks, place, tickets, SET_MONEY } from './lib.mjs';
import { Vec3 } from 'vec3';

const a = await join('Gamer');
say('op Gamer');
say('gamemode creative Gamer');
say(SET_MONEY.replace('{player}', 'Gamer').replace('{amount}', '100000'));
await wait(1000);
say('tp Gamer 110.5 -60 -59.5 180 0');
await wait(1500);

// On the stool as the server last said (the bot's own idea of it lags behind).
let seated = false;
a._client.on('set_passengers', p => { if (p.passengers.includes(a.entity.id)) seated = p.entityId; else if (p.entityId === seated) seated = false; });

const byEvent = !!a.registry.protocol.play.toServer.types.packet_player_input;
const held = new Set();
const send = () => {
  const on = k => held.has(k);
  if (byEvent) {
    a._client.write('player_input', { inputs: { forward: on('w'), backward: on('s'), left: on('a'), right: on('d'), jump: on('space'), shift: on('sneak'), sprint: false } });
  } else {
    a._client.write('steer_vehicle', { sideways: on('a') - on('d'), forward: on('w') - on('s'), jump: (on('space') ? 1 : 0) | (on('sneak') ? 2 : 0) });
  }
};
// From 1.21.3 to 1.21.5 the game says that it sneaks in a packet of its own, too.
const ownSneak = byEvent && JSON.stringify(a.registry.protocol.play.toServer.types.packet_entity_action).includes('start_sneaking');
const sneaks = on => { if (ownSneak) a._client.write('entity_action', { entityId: a.entity.id, actionId: on ? 'start_sneaking' : 'stop_sneaking', jumpBoost: 0 }); };
// The older game sends them every tick while seated.
const sending = byEvent ? null : setInterval(() => { if (seated !== false) send(); }, 50);
const press = async (k, ms = 150) => {
  held.add(k);
  if (k === 'sneak') sneaks(true);
  if (byEvent) send();
  await wait(ms);
  held.delete(k);
  if (k === 'sneak') sneaks(false);
  if (byEvent) send();
  await wait(150);
};

const at = a.entity.position.clone();
check(!!await place(a, 'retro'), 'cabinet placed');
await wait(1500);
const base = new Vec3(at.x, -60, at.z - 3);
const boxes = clicks(a, base, 3);
check(boxes.length === 3, `cabinet and stool can be clicked (${boxes.length})`);
a.lines = [];
a.activateEntity(boxes[0]);
check(!!await waitLine(a, /\[bar\] A snake that grows/, 3000), 'sat down, the menu explains Snake');
await wait(300);
check(seated !== false, 'sitting on the stool');

a.lines = [];
await press('s');
check(!!await waitLine(a, /\[bar\] Join equal numbers/, 2000), 'S goes down to Number merge');
await press('s');
check(!!await waitLine(a, /\[bar\] Bounce the ball/, 2000), 'S goes down to Bricks');
await press('w', 600);
check(!!await waitLine(a, /\[bar\] Join equal numbers/, 2000), 'W goes up to Number merge');
await wait(300);
check(!a.lines.some(l => /A snake that grows/.test(l)), 'holding W moves one step only');

const before = await tickets(a);
a.lines = [];
await press('space');
check(!!await waitLine(a, /\[bar\] W A S D push the tiles/, 2000), 'Space starts the game');
await wait(3500);
// Pushed round and round, tiles meet: points only come if the keys get to the game.
for (let i = 0; i < 40; i++) await press('asdw'[i % 4], 100);

a.lines = [];
await press('sneak', 500);
check(!!await waitLine(a, /\[bar\] Sneak again to end/, 2000), 'the first sneak only asks');
check(seated !== false, 'still sitting');
check(!a.lines.some(l => /^Number merge \d/.test(l)), 'the game goes on');
await wait(150);
await press('sneak', 200);
const line = await waitLine(a, /^Number merge [\d,]+ points/, 3000);
const score = line ? Number(line.match(/merge ([\d,]+) points/)[1].replace(',', '')) : 0;
check(score > 0, `the second sneak ends it, with points from the keys: ${line}`);
await wait(500);
check(seated === false, 'stood up');
check(await tickets(a) === before + Math.floor(score * 0.01), 'tickets for the score');

clearInterval(sending);
say('tp Gamer 110.5 -60 -59.5 180 0');
await wait(1000);
await a.lookAt(base.offset(0, 0.7, 0), true);
a.chat('/arcade remove');
check(!!await waitLine(a, /removed/i, 3000), 'removed');
a.quit();
console.log(failures() === 0 ? 'all checks passed' : `${failures()} checks failed`);
process.exit(failures() === 0 ? 0 : 1);
