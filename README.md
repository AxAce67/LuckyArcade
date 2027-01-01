<div align="center">

<img src=".github/icon.png" width="96" height="96" alt="">

# Lucky Arcade

Adds arcade machines and a ticket exchange for prizes (Minecraft plugin, Paper / Purpur)

[![build](https://img.shields.io/github/actions/workflow/status/AxAce67/LuckyArcade/ci.yml?branch=main)](https://github.com/AxAce67/LuckyArcade/actions/workflows/ci.yml) ![Paper](https://img.shields.io/badge/Paper-1.21.1%2B-62B47A) ![Java](https://img.shields.io/badge/Java-21%2B-E76F00) [![license](https://img.shields.io/badge/license-MIT-blue)](LICENSE)

**English** | [日本語](README.ja.md)

</div>

Build an arcade with ten machines, from whack-a-mole to air hockey, and a retro cabinet with five more games. Players spend in-game money to play and trade their tickets for prizes you choose.

![The arcade floor](docs/images/hall-en.jpg)

## Getting started

1. Put the jars for LuckyArcade, Vault or VaultUnlocked, and an economy plugin such as Ballast Economy in `plugins/`. Start the server.
2. As an admin, look at the floor and run `/arcade place mole`. Stand in front of the machine and click to play.
3. Hold an item and run `/arcade prize add 50` to offer it for 50 tickets. Check the prize list with `/arcade prizes`.

## Arcade machines

Expand a machine for its controls and a demo. To place one, aim at the floor and run the command next to its name.

<details>
<summary><strong>Whack-a-mole</strong> · <code>/arcade place mole</code></summary>

Wait for the countdown, then aim at a mole as it pops out of a hole and hit it. A regular mole scores one point and a golden one scores three.

![Whack-a-mole](docs/images/mole-en.gif)

</details>

<details>
<summary><strong>Shooting gallery</strong> · <code>/arcade place shooting</code></summary>

Aim at a moving target and left-click to shoot. Higher rows score more. A gold target is worth five points on any row.

![Shooting gallery](docs/images/shooting-en.gif)

</details>

<details>
<summary><strong>Basketball</strong> · <code>/arcade place basket</code></summary>

Look at the hoop and click to throw. If the ball falls short, aim a little higher on your next shot.

![Basketball](docs/images/basket-en.gif)

</details>

<details>
<summary><strong>Air hockey</strong> · <code>/arcade place hockey</code></summary>

Click one end and wait for a friend to join at the other end. Click again to play the computer straight away. Your mallet follows where you look on the table.

![Air hockey](docs/images/hockey-en.gif)

</details>

<details>
<summary><strong>Crane game</strong> · <code>/arcade place crane</code></summary>

Hold right-click on 1 to move the claw right. Release it, then hold 2 to move towards the back. Line up the black mark on the floor with a prize and let go to drop the claw.

![Crane game](docs/images/crane-en.gif)

</details>

<details>
<summary><strong>Capsule machine</strong> · <code>/arcade place gacha</code></summary>

Click the machine to turn the handle. The colour of the capsule determines how many tickets you get.

![Capsule machine](docs/images/gacha-en.gif)

</details>

<details>
<summary><strong>Medal pusher</strong> · <code>/arcade place pusher</code></summary>

Look where you want to drop a medal and click. Hit the moving pocket at the back to spin the reels. Sneak and right-click to finish and exchange your winnings for tickets.

![Medal pusher](docs/images/pusher-en.gif)

</details>

<details>
<summary><strong>Stack Up</strong> · <code>/arcade place stacker</code></summary>

Click to stop the moving lights above the row below. Any overhang falls away, leaving a narrower row to line up next time.

![Stack Up](docs/images/stacker-en.gif)

</details>

<details>
<summary><strong>Punching machine</strong> · <code>/arcade place punch</code></summary>

Left-click the pad when the meter reaches the top. By default, your score is the sum of three punches.

![Punching machine](docs/images/punch-en.gif)

</details>

<details>
<summary><strong>Hammer</strong> · <code>/arcade place hammer</code></summary>

Click as the moving light reaches the green zone. Stop it dead on to ring the bell at the top of the tower.

![Hammer](docs/images/hammer-en.gif)

</details>

## Retro cabinet

`/arcade place retro`

Click the cabinet to sit down. Choose a game with W and S, then press Space to pay and start. Press the sneak key twice to leave a game early.

<details>
<summary><strong>Snake</strong> · SNAKE</summary>

Steer with W, A, S and D to eat food and grow. Hitting the wall or your own tail ends the game.

![Snake](docs/images/snake-en.gif)

</details>

<details>
<summary><strong>Number merge</strong> · MERGE</summary>

Use W, A, S and D to slide the board. Two matching tiles merge, so two 2s make a 4 and two 4s make an 8.

![Number merge](docs/images/merge-en.gif)

</details>

<details>
<summary><strong>Bricks</strong> · BRICKS</summary>

Press Space to launch the ball. Move the paddle with A and D to bounce it back and clear the bricks.

![Bricks](docs/images/bricks-en.gif)

</details>

<details>
<summary><strong>Falling blocks</strong> · BLOCKS</summary>

Move with A and D, rotate with W, and hold S to fall faster. Press Space to drop the piece immediately. A full row disappears.

![Falling blocks](docs/images/blocks-en.gif)

</details>

<details>
<summary><strong>Dodge</strong> · DODGE</summary>

Use A and D to dodge falling rocks. Score a point for every second you survive and five more for each star you collect.

![Dodge](docs/images/dodge-en.gif)

</details>

## Prize counter

By default, 20 tickets buy 16 cookies. Check your balance with `/arcade tickets`, then run `/arcade prizes` and click the prize you want.

![Trading 20 of 100 tickets for 16 cookies](docs/images/prizes-en.gif)

Use `/arcade place counter` to place a counter. Set `prizes-anywhere` to `false` in `config.yml` to require players to visit it.

## Commands and permissions

| Command | Action | Permission |
|---|---|---|
| `/arcade` | Open the menu | `luckyarcade.play` |
| `/arcade tickets` | Check your tickets | `luckyarcade.play` |
| `/arcade prizes` | Redeem tickets | `luckyarcade.play` |
| `/arcade top` | View high scores | `luckyarcade.play` |
| `/arcade odds` | Check prices and payouts | `luckyarcade.play` |
| `/arcade place <type>` | Place a machine on the floor | `luckyarcade.admin` |
| `/arcade remove` | Remove the machine in front of you | `luckyarcade.admin` |
| `/arcade prize add <tickets>` | Set the held item as a prize at this ticket price | `luckyarcade.admin` |
| `/arcade prize crane <weight>` | Add the held item to the crane with a weight from 1 to 1000 | `luckyarcade.admin` |
| `/arcade prize list` | List prize numbers | `luckyarcade.admin` |
| `/arcade prize remove <number>` | Remove a prize by number | `luckyarcade.admin` |
| `/arcade tickets <give/take/set> <player> <amount>` | Give, take or set a player’s tickets | `luckyarcade.admin` |
| `/arcade reload` | Reload the configuration | `luckyarcade.admin` |

Counter prizes cost at least one ticket. Correct invalid entries in prizes.yml before reloading. A failed reload keeps the current prizes and pauses edits until a successful reload. The previous file is saved as prizes.yml.bak when you edit prizes in game.

By default all players have `luckyarcade.play`. Operators also have `luckyarcade.admin`.

## Configuration

See [config.yml](paper/src/main/resources/config.yml) for all defaults. Edit `plugins/LuckyArcade/config.yml` and run `/arcade reload`.

| Setting | Default | Effect |
|---|---|---|
| `language` | `auto` | Follow the player’s language, or choose `ja` or `en` |
| `games.mole.price` | 100 | Price per round of whack-a-mole |
| `games.mole.seconds` | 30 | Round length in seconds |
| `games.mole.tickets-per-point` | 1 | Tickets per point |
| `prizes-anywhere` | `true` | Set to `false` to limit regular players to the prize counter |
| `pack.port` | 8175 | Port for the resource pack |
| `pack.url` | Empty | URL if you host the pack yourself |
| `pack.required` | `false` | Require players to accept the pack when enabled |

## Requirements

- Paper 1.21.1 or later. Use Java 21 or the newer version your server requires
- Vault or VaultUnlocked and an economy plugin to charge for games
- English and Japanese menus and chat. Players need no client mods

For in-game use only. Do not charge real money or convertible currency for plays, or let players cash out tickets, prizes or winnings.

bStats collects the server version, player count and [other usage statistics](https://bstats.org/docs/server-owners). To opt out, set `enabled: false` in `plugins/bStats/config.yml` and restart the server.

### Resource pack

The server offers a resource pack on port 8175 by default. Players who accept see custom 3D models. Players who decline can still play on machines made of blocks.

## Build

Run `./gradlew build` with Java 25. The plugin jar is in `paper/build/libs/`.

## License

[MIT](LICENSE)
