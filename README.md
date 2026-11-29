# Basketball

A basketball plugin for **LushMC**, built for **Folia 26.1.2** (Minecraft 26.1.x) and Java 25.

Everything is written against Folia's regionised threading model, not just "works on Paper": there
is no `BukkitScheduler` use, no cross-region entity access, and no global loop that walks entities.

## Features

- **Physical ball** — right-click to shoot, sneak-right-click to lob. The ball leaves your hand,
  lands on the floor as a real item, and anyone can pick it back up.
- **Hoops** — `/bb hoop create <name>` while looking at a block. The rim floats half a block above
  that block; a ball falling through it scores.
- **Automatic scoring** — 2 points normally, 3 from beyond the three-point line (configurable).
- **Courts** — cuboid regions with red/blue spawns. Hoops inside the active court are the ones that
  score, so two courts in one world do not interfere.
- **Teams and matches** — `/bb join red|blue`, then `/bb start [seconds]`. Live sidebar with both
  scores and the clock, win announcement, titles, and `/bb stop` / `/bb reset`.
- **Statistics** — lifetime points per player in `stats.yml`, `/bb stats [player]` and a top five.

## Install

1. Drop `Basketball-1.0.jar` into `plugins/` on your Folia server.
2. Start the server. `config.yml` is created automatically.
3. `/bb ball` and shoot, or set up a court:

```
/bb court pos1            # stand at one corner
/bb court pos2            # stand at the opposite corner
/bb court create main     # creates and selects the court
/bb court setspawn main red
/bb court setspawn main blue
/bb hoop create centre    # look at the block the net should sit on
```

4. Players run `/bb join red` or `/bb join blue`; staff run `/bb start 300`.

## Commands

| Command | Permission | What it does |
|---|---|---|
| `/bb help` | — | Command list |
| `/bb ball [player]` | `basketball.give` | Hand out basketballs |
| `/bb join <red\|blue>` / `/bb leave` | `basketball.use` | Queue for the next match |
| `/bb score` | — | Current score and time left |
| `/bb stats [player]` | `basketball.stats` | Lifetime points and leaderboard |
| `/bb hoop create <name>` | `basketball.admin` | Create a hoop from the block you are looking at |
| `/bb hoop remove <name>` / `list` | `basketball.admin` | Manage hoops |
| `/bb court pos1` / `pos2` | `basketball.admin` | Set the court corners |
| `/bb court create/delete/select <name>` | `basketball.admin` | Manage courts |
| `/bb court setspawn <name> <red\|blue>` | `basketball.admin` | Set team spawns |
| `/bb court list` | `basketball.admin` | List courts, marking the active one |
| `/bb start [seconds]` / `stop` / `reset` | `basketball.admin` | Match control |
| `/bb reload` | `basketball.admin` | Reload config, hoops and courts |

Alias: `/basketball`. All admin commands also work from the console where they do not need a
player's position.

## Configuration

`config.yml` controls the ball material, throw power, shot cooldown, ball lifetime, hoop radius and
height, rim offset, point values, the three-point distance, the default match length and the sidebar
title. Hoops, courts and the active court are written back into the same file by the plugin.

## How scoring is detected

A ball's flight is ticked by a task attached to the ball entity, so it only ever reads its own
position and velocity. Each tick compares the ball's Y to the previous tick: if it crossed the rim
plane downwards while inside the ring radius, it scores. Because the rim sits above the block the
hoop was created on, that plane is in open air — the ball passes through it before hitting anything.

## Folia threading notes

| Work | Thread |
|---|---|
| Ball flight, landings, pickups | The ball entity's scheduler |
| Sidebar rendering, teleports, item grants | Each player's own scheduler |
| Scores, match start/end, timer, broadcasts, stats | Global region scheduler |
| Hoop particles and sounds | The hoop's region scheduler |
| `stats.yml` writes | Async scheduler, from a snapshot |

## Build

```
mvn package
```

Java 25 and Maven are required. The jar lands in `target/Basketball-1.0.jar`.
CI (`.github/workflows/build.yml`) builds it on every push to `main` and uploads the artifact.
