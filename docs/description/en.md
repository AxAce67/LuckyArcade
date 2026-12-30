Build an arcade with ten machines, from whack-a-mole to air hockey, and a retro cabinet with five more games. Players spend in-game money to play and trade their tickets for prizes you choose.

## How to play

### Crane game

![Crane game](../images/crane-en.gif)

Hold right-click on 1 to move the claw right. Release it, then hold 2 to move towards the back. Line up the black mark on the floor with a prize and let go to drop the claw.

### Air hockey

![Air hockey](../images/hockey-en.gif)

Click one end and wait for a friend to join at the other end. Click again to play the computer straight away. Your mallet follows where you look on the table.

### Number merge on the retro cabinet

![Number merge](../images/merge-en.gif)

Select MERGE with W and S, then press Space. Slide the tiles with W, A, S and D to combine matching numbers. The same cabinet also plays Snake, Bricks, Falling Blocks and Dodge.

### More machines

- Whack-a-mole, shooting gallery and basketball
- Stack Up, punching machine and hammer
- Capsule machine and medal pusher

## Trade tickets for prizes

![Exchanging 20 tickets for cookies](../images/prizes-en.gif)

By default, 20 tickets buy 16 cookies. Check your balance with `/arcade tickets`, then run `/arcade prizes` and click the prize you want.

## Getting started

1. Put the jars for LuckyArcade, Vault or VaultUnlocked, and an economy plugin such as Ballast Economy in `plugins/`. Start the server.
2. As an admin, look at the floor and run `/arcade place mole`. Stand in front of the machine and click to play.
3. Hold an item and run `/arcade prize add 50` to offer it for 50 tickets. Check the prize list with `/arcade prizes`.

## Commands

| Command | Action |
|---|---|
| `/arcade` | Open the menu |
| `/arcade tickets` | Check your tickets |
| `/arcade prizes` | Redeem tickets |
| `/arcade top` | View high scores |
| `/arcade odds` | Check prices and payouts |
| `/arcade place <type>` | Place a machine on the floor |
| `/arcade remove` | Remove the machine in front of you |

## Requirements

- Paper 1.21.1 or later. Use Java 21 or the newer version your server requires
- Vault or VaultUnlocked and an economy plugin to charge for games
- English and Japanese menus and chat. Players need no client mods

For in-game use only. Do not charge real money or convertible currency for plays, or let players cash out tickets, prizes or winnings.

bStats collects the server version, player count and [other usage statistics](https://bstats.org/docs/server-owners). To opt out, set `enabled: false` in `plugins/bStats/config.yml` and restart the server.

### Resource pack

The server offers a resource pack on port 8175 by default. Players who accept see custom 3D models. Players who decline can still play on machines made of blocks.

Report bugs on [GitHub](https://github.com/AxAce67/LuckyArcade/issues).
