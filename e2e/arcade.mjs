// Plays every machine once: whack-a-mole, the shooting gallery, the crane, and trades tickets at the counter.
import { join, wait, say, check, failures, waitLine, tickets, clicks, place, SET_MONEY } from './lib.mjs';
import { Vec3 } from 'vec3';

const a = await join('Arcader');
say('op Arcader');
say('gamemode creative Arcader');
say(SET_MONEY.replace('{player}', 'Arcader').replace('{amount}', '100000'));
await wait(1500);

// Each machine gets its own spot, on empty flat ground (x 60 to 90, z -60): there are builds around z 60.
async function spot(x) {
  say(`tp Arcader ${x}.5 -60 -59.5 180 0`);
  await wait(1500);
  return a.entity.position.clone();
}

// --- Whack-a-mole ---
let at = await spot(60);
check(!!await place(a, 'mole'), 'mole placed');
await wait(1000);
let base = new Vec3(at.x, -60, at.z - 3);
let boxes = clicks(a, base, 2.5);
check(boxes.length >= 9, `mole has click spots (${boxes.length})`);
let before = await tickets(a);
const holes = boxes.filter(e => e.position.y > -59.4);
check(holes.length === 9, `nine holes (${holes.length})`);
const start = boxes.find(e => e.position.y < -59.4);
a.lines = [];
a.activateEntity(start);
check(!!await waitLine(a, /Whack-a-mole!/, 3000), 'mole round started');
await wait(3000);
for (let t = 0; t < 31000; t += 60) {
  a.attack(holes[(t / 60) % holes.length]);
  await wait(60);
}
let line = await waitLine(a, /^Whack-a-mole \d+ points/, 8000);
check(!!line, `mole result: ${line}`);
const moleScore = line ? Number(line.match(/(\d+) points/)[1]) : 0;
check(moleScore > 0, `hit some moles (${moleScore})`);
let after = await tickets(a);
check(after === before + moleScore, `tickets ${before} -> ${after} (+${moleScore})`);

// --- Shooting gallery ---
at = await spot(70);
check(!!await place(a, 'shooting'), 'shooting gallery placed');
await wait(1000);
base = new Vec3(at.x, -60, at.z - 3);
boxes = clicks(a, base, 2);
check(boxes.length >= 3, `counter has click spots (${boxes.length})`);
before = after;
a.lines = [];
a.activateEntity(boxes[0]);
check(!!await waitLine(a, /Shooting gallery!/, 3000), 'shooting round started');
// The rows' middles, at the lane: targets cross them.
for (let i = 0; i < 15; i++) {
  const row = [1.05, 1.55, 2.05][i % 3];
  await a.lookAt(new Vec3(base.x, base.y + row, base.z - 2.2), true);
  await wait(900);
  a.swingArm('right');
  await wait(900);
}
line = await waitLine(a, /^Shooting gallery \d+ points/, 8000);
check(!!line, `shooting result: ${line}`);
const shootScore = line ? Number(line.match(/(\d+) points/)[1]) : 0;
after = await tickets(a);
check(after === before + shootScore, `tickets ${before} -> ${after} (+${shootScore})`);

// --- Crane ---
at = await spot(80);
check(!!await place(a, 'crane'), 'crane placed');
await wait(1000);
base = new Vec3(at.x, -60, at.z - 3);
boxes = clicks(a, base, 3).sort((p, q) => p.position.x - q.position.x);
check(boxes.length === 2, `crane has two buttons (${boxes.length})`);
const [one, two] = boxes;
a.lines = [];
a.activateEntity(two);
check(!!await waitLine(a, /Press the .*1 → button first/, 2000), 'button 2 first only says to press 1');
// Holding right-click repeats the click every four ticks, as the game does.
const hold = async (e, ms) => { for (let t = 0; t < ms; t += 200) { a.activateEntity(e); await wait(200); } };
await hold(one, 1200);
check(!!await waitLine(a, /Crane game!/, 3000), 'button 1 starts the crane');
check(!!await waitLine(a, /Now hold .*2 ↑/, 2000), 'letting go of button 1 stops it');
// Free to walk between the buttons: a step to the side and back.
let from = a.entity.position.clone();
a.setControlState('left', true);
await wait(500);
a.setControlState('left', false);
await wait(300);
check(a.entity.position.distanceTo(from) > 0.3, 'walks between the two buttons');
a.setControlState('right', true);
await wait(500);
a.setControlState('right', false);
await wait(300);
// A single tap does not end the step: the claw waits for a real hold.
a.lines = [];
a.activateEntity(two);
await wait(1500);
check(!a.lines.some(l => /You won a prize|Missed|So close/.test(l)), 'a tap on button 2 does not drop the claw');
await hold(two, 800);
line = await waitLine(a, /You won a prize|Missed|So close/, 12000);
check(!!line, `crane result after button 2: ${line}`);

// --- Prize counter ---
at = await spot(90);
check(!!await place(a, 'counter'), 'counter placed');
await wait(1000);
base = new Vec3(at.x, -60, at.z - 3);
boxes = clicks(a, base, 3);
check(boxes.length >= 3, `counter has click spots (${boxes.length})`);
say('arcade tickets set Arcader 500');
await wait(800);
before = await tickets(a);
const opened = new Promise(r => a.once('windowOpen', r));
a.activateEntity(boxes[0]);
const win = await Promise.race([opened, wait(3000).then(() => null)]);
check(!!win, 'prize menu opened');
if (win) {
  a.lines = [];
  await a.clickWindow(0, 0, 0);
  line = await waitLine(a, /Traded for/, 3000);
  check(!!line, `traded: ${line}`);
  a.closeWindow(win);
}
after = await tickets(a);
check(after === before - 20, `tickets ${before} -> ${after} (-20 for the cookies)`);

// --- Commands ---
a.lines = [];
a.chat('/arcade top');
check(!!await waitLine(a, /Whack-a-mole: this week's high scores/, 3000), '/arcade top');
check(!!await waitLine(a, /Arcader/, 3000), 'the bot is on the board');
a.chat('/arcade odds');
check(!!await waitLine(a, /Crane game .*to win right over a prize/, 3000), '/arcade odds');

// Clean up the machines.
for (const x of [60, 70, 80, 90]) {
  await spot(x);
  await a.lookAt(new Vec3(x + 0.5, -59.3, -62.0), true);
  await wait(300);
  a.lines = [];
  a.chat('/arcade remove');
  await waitLine(a, /removed/i, 2000);
}
a.quit();
console.log(failures() === 0 ? 'all checks passed' : `${failures()} checks failed`);
process.exit(failures() === 0 ? 0 : 1);
