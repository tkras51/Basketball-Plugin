# Basketball

A basketball plugin for **Folia 26.1.2** (Minecraft 26.1.x) and Java 25.

Everything runs on Folia's regionised threading model: ball flight is ticked by the ball's own
entity scheduler, match state lives on the global region thread, player actions run on that
player's scheduler, and court block changes run on the court's region thread.

## What it does

- **Builds a real court with one command.** `/bb court build <name> halfcourt|fullcourt` lays a
  wooden floor with painted sidelines, baselines, key, free-throw circles, centre circle and
  three-point arcs, clears the space above it, raises a pole and a 3×2 backboard at each end, adds
  two team spawns and **creates the scoring hoop with the court** — the hoops are registered in the
  same build, so a court can never appear without them. You stand at the centre and face the
  direction the court should run.
- **Two court types.** A 15×15 shootaround halfcourt with one hoop, and a 15×29 full court with a
  hoop at each end.
- **NBA 2K-style shot meter.** Right-click to start the meter, then right-click or left-click in
  the green window to release. Green is a perfect shot, yellow is slightly early/late, red sprays
  wide. Shots fire no matter where you are looking — the sky, a wall, the floor — and always go at
  the hoop on your court.
- **Shot and pump-fake animations.** The player swings the shooting arm and a copy of the ball
  lifts out of their hands on every release; a pump fake does the same and pulls the ball back down
  without throwing it.
- **A real basketball item.** The ball is its own tagged item with a name, lore and a stack size
  of one. Point a resource pack at it with `ball.custom-model-data` or a 1.21.4+ item model key.
- **A real shot arc.** The ball is launched on a solved ballistic arc that rises above the rim and
  drops through it. It renders as the basketball itself, with an orange dust trail.
- **Custom animations.** Player shot and pump-fake animation, shot trail, green/yellow/red release
  bursts, net swirl on a make, rim and net particles on every hoop, court-build sweep, tip-off
  fireworks, scoreboard and titles.
- **Menus for everyone.** Players get Play, Shootaround, Lobby, Stats and a guide. Staff get a
  separate row for building courts, managing courts, match control and reloading.
- **Games from 1v1 to 5v5.** Pick a court type, pick a team size, pick a colour. The match starts
  automatically when both teams are full.
- **Lifetime stats** in `stats.yml`, plus `/bb stats [player]` and a top five.

## Install

1. Drop `Basketball-1.3.jar` into `plugins/` on your Folia server.
2. Start the server. `config.yml` is created automatically.
3. Open the menu with `/bb`.

## Quick start (staff)

Stand at the exact centre of where the court should be, face the direction it should run, then:

```
/bb court build downtown halfcourt
```

or, for a full court:

```
/bb court build maincourt fullcourt
```

The build replaces the floor under you, clears **12 blocks of headroom**, paints the court, adds the
poles, backboards, hoops and spawns, registers the court with its hoops and makes it the active
court. The direction you face is snapped to the nearest cardinal direction, and the hoop end is the
way you are looking. If you build in mid-air the floor gets a stone foundation under it.

From the console, or to build at an exact spot, pass a world and block coordinates (`y` is the
floor block, so players stand at `y + 1`):

```
/bb court build downtown halfcourt world 120 64 -340 north
```

### What the builder puts down

| Part | Blocks |
|---|---|
| Floor | Oak planks, 15 wide, 15 or 29 long |
| Lines | White concrete sidelines, baselines, half-court line and centre circle |
| Key | Light blue paint inside a white outline, 6 × 5 at each hoop end |
| Free-throw circle | White concrete arc on the court side of the key |
| Three-point line | White concrete arc 6.5 blocks from the hoop, with straight lines to the baseline |
| Backboard | 3 × 2 white concrete with a black target square, on the baseline |
| Pole | Gray concrete from the floor to the backboard |
| Hoop | Registered rim three blocks above the floor, drawn with the orange rim/net particles, left as air so the ball can fall through |
| Spawns | Red and blue team spawns inside the court, facing the hoop |

Then players just run `/bb`, choose Play a Game, choose the court type, choose a team size and pick
a colour. Both teams fill, and the match starts.

## Court types and modes

| Court | Size | Hoops | Formats |
|---|---|---|---|
| Halfcourt | 15 × 15 blocks | 1 | Shootaround, 1v1, 2v2, 3v3 |
| Full Court | 15 × 29 blocks | 2 | 3v3, 4v4, 5v5 |

The lobby enforces the rules, not just the menu:

- **1v1 and 2v2** are halfcourt only.
- **4v4 and 5v5** are full court only.
- **3v3** works on either.

If no court of the requested type exists, the menu says so and tells players to ask staff to build
one.

## Shooting

1. Hold a basketball — main hand or off hand.
2. **Right-click once** to start the shot meter. It appears as a boss bar above your hotbar and
   fills over about 1.15 seconds, and the player lifts the ball into a shooting stance.
3. **Right-click or left-click inside the green window** to release. The player swings the shooting
   arm and the ball flies.
4. **Sneak** (or sneak + right-click) cancels the shot with a pump fake: arm swing, the ball comes
   up out of the hands and drops back without being released.

Where you aim does not matter. Right-clicking the sky, a distant block, a wall or the floor all
start and release the shot the same way, and the ball always goes at the hoop — the hoop in front
of your crosshair if there is one, otherwise the nearest hoop on the court.

What the release means:

| Release | Result |
|---|---|
| Green | Perfect release. The shot is aimed dead centre and drops through the rim. |
| Yellow | Slightly early or late. Small miss chance, still a good look. |
| Red | Way off. The shot sprays wide of the hoop. |

You shoot at the nearest hoop roughly in front of your crosshair (within 36 blocks and about 65°
of your view). If no hoop is in front of you, the shot goes to the closest hoop within 24 blocks,
and only an empty court gives you an air ball.

`shooting.meter-ms`, `shooting.green-start` and `shooting.green-end` control how forgiving the
meter is. `shooting.arc` makes the shot slower and higher; `shooting.trail` turns the orange ball trail on
or off. The rim and net particles on every hoop are always on.

## The basketball item

Every ball handed out by `/bb ball` or the Shootaround menu is the same custom item:

- Named **Basketball**, gold, with lore for the controls.
- Tagged in persistent data, so renaming it or swapping materials cannot fake a ball and a resource
  pack cannot break scoring.
- Stack size **1** — one ball is one item.
- Identified in inventory by `ball.material` (default `MAGMA_CREAM`, an orange ball).

To give it a real basketball texture, either set `ball.custom-model-data` and point your resource
pack at that value, or set `ball.item-model: namespace:model` on 1.21.4+ and ship an item model. Both
are off by default, so the plugin looks the same with or without a pack.

## Menus

Run `/bb` (or `/bb menu`, `/bb play`) to open the main menu.

**Players**

- **Play a Game** — choose Halfcourt or Full Court, then a team size, then Red or Blue.
- **Shootaround** — teleport to a built halfcourt and receive a basketball. No clock, no teams.
- **Lobby Status / Leave the Lobby** — see the current format and team counts, or leave the queue.
- **My Stats** — your lifetime points and the top five scorers.
- **How to Play** — controls, release timing and the mode rules, with clickable explanations.

**Staff** (`basketball.admin`)

- **Build a Court** — halfcourt or full court, built around you.
- **Manage Courts** — every built court with its type, modes and active state. Left-click selects
  a court; shift-click opens a delete confirmation. Deleting removes the court and its hoops, but
  leaves the built blocks in the world.
- **Match Control** — start the current lobby, end a match, reset the lobby or reload the plugin.
- **Reload** — reloads `config.yml`, hoops and courts.

## Commands

| Command | Permission | What it does |
|---|---|---|
| `/bb` / `/bb menu` / `/bb play` | `basketball.use` | Open the main menu |
| `/bb shootaround` | `basketball.use` | Teleport to a halfcourt with a ball |
| `/bb leave` | `basketball.use` | Leave the lobby |
| `/bb ball [player]` | `basketball.give` | Hand out a basketball |
| `/bb score` | — | Current score, time left, or lobby status |
| `/bb stats [player]` | `basketball.stats` | Lifetime points and top five |
| `/bb court build <name> <halfcourt\|fullcourt>` | `basketball.admin` | Build and register a real court at your feet |
| `/bb court build <name> <type> <world> <x> <y> <z> [facing]` | `basketball.admin` | Build at an exact spot, or from the console |
| `/bb court list` | `basketball.admin` | List courts, types, modes and the active court |
| `/bb court select <name>` | `basketball.admin` | Make a court the active court |
| `/bb court delete <name>` | `basketball.admin` | Remove a court and its hoops (blocks stay) |
| `/bb start [seconds]` | `basketball.admin` | Start the current lobby immediately |
| `/bb stop` | `basketball.admin` | End the running match |
| `/bb reset` | `basketball.admin` | End the match and clear the lobby |
| `/bb reload` | `basketball.admin` | Reload config, hoops and courts |
| `/bb hoop create <name>` | `basketball.admin` | Advanced: add a manual hoop while looking at a block |
| `/bb hoop remove <name>` / `list` | `basketball.admin` | Manage manual hoops |

Alias: `/basketball`. Admin commands also work from the console where they do not need a player's
position or inventory.

## Configuration

`config.yml` covers:

- `ball.material`, `ball.custom-model-data`, `ball.item-model`, `ball.cooldown-ticks`,
  `ball.despawn-seconds`
- `shooting.meter-ms`, `shooting.green-start`, `shooting.green-end`, `shooting.arc`,
  `shooting.trail`
- `hoop.radius`, `hoop.height`, `hoop.rim-offset`, `hoop.points`, `hoop.three-point-points`,
  `hoop.three-point-distance`
- `match.default-duration-seconds`, `match.scoreboard-title`

Courts and hoops are written back into the same file by the plugin. `stats.yml` holds lifetime
points.

## How scoring works

A shot is a real projectile with Minecraft gravity and drag. `ShotSolver` picks a flight time that
leaves room for the ball to rise and fall, then solves the upward launch speed so the arc passes
through the target point. The ball's flight is ticked by a task attached to the ball entity. Each
tick compares the ball's Y with the previous tick: if it crossed the rim plane downwards while
inside the ring radius, it scores. Because the rim is not built from blocks, the ball can actually
fall through it.

Points are 2 normally and 3 from beyond `hoop.three-point-distance`. Every make plays a net-swirl
animation on the hoop's own region thread and updates the scoreboard, stats and chat.

## Reloading and rebuilding

- `/bb reload` reloads config, hoops and courts and restarts the rim/net particle tasks.
- Rebuilding a court with an existing name is refused. Delete it first, or pick another name.
- Deleting a court removes its `rim-1`/`rim-2` hoops. The floor and backboards are left alone, so
  you can rebuild over the same spot.
- Rebuilding is refused while a court of that name exists. Every build creates its hoops from
  scratch and drops any old `name-rim-*` hoops first, so a court and its hoops are always saved
  together.

## Folia threading notes

| Work | Thread |
|---|---|
| Ball flight, trail particles, landings, pickups | The ball entity's scheduler |
| Shot meter, boss bar, release feedback | The shooter's entity scheduler |
| Sidebar, teleports, item grants | Each player's own scheduler |
| Scores, match start/end, timer, broadcasts, stats | Global region scheduler |
| Court building, hoop rim/net particles, score animation | The court/hoop's region scheduler |

Courts are built inside the region that owns the centre block. On Folia, keep the build centre at
least 15 blocks away from a region border (regions are 256 blocks wide by default).
| `stats.yml` writes | Async scheduler, from a snapshot |

## Build

```
mvn package
```

Java 25 and Maven are required. The jar lands in `target/Basketball-1.3.jar`.
CI (`.github/workflows/build.yml`) builds it on every push to `main` and uploads the artifact.
