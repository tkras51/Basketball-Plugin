# Basketball

A basketball plugin for **Folia 26.1.2** (Minecraft 26.1.x) and Java 25, playable from 1v1 to 5v5.

Everything runs on Folia's regionised threading model: ball flight is ticked by the ball's own
entity scheduler, match state lives on the global region thread, player actions run on that
player's scheduler, and court block changes run on the court's region thread.

**[Download the resource pack](https://github.com/tkras51/Basketball-Plugin/raw/main/Basketball-ResourcePack.zip)** —
it turns the ball from a magma cube into a real basketball. See
[The basketball resource pack](#the-basketball-resource-pack).

## What it does

- **One ball, one holder.** A match is not two people shooting at the same rim. The opening
  possession is checked to a **random player**, and only the player holding the ball can shoot.
  Possession moves on a make, a steal, a rebound or a shot clock violation.
- **The court is sealed for the match.** The perimeter is walled in with invisible barrier blocks
  from the moment the tip-off starts until full time, and anyone standing on the court who is not
  in the game is moved off it. A live game is exactly the players in it.
- **Contested shots.** A defender within `defense.contest-radius` shrinks the green window and
  widens the miss on both ends. The meter shows `CONTESTED 63%` while it is happening, so a
  smothered shot is visibly harder than an open one.
- **Reach-in steals.** A defender with empty hands right-clicks near the ball handler to swipe at
  the ball. It succeeds `defense.steal-chance` of the time and has a short cooldown, so defense is
  a risk rather than a free button. This is what makes the handler have to manoeuvre.
- **A real shot clock.** `match.shot-clock-seconds` (24 by default) per possession, reset on every
  change of possession and after an offensive rebound, with a short grace while a shot is in the
  air. Running it out is a turnover.
- **NBA 2K shot meter.** The boss bar is red outside the release window and **green** inside it,
  and the title above it is a matching ruler with a **white marker that drags across it**. Release
  while the white marker is in the green. A perfect green release drops straight through; early or
  late sends the ball off line.
- **A live scoreboard.** Score, game clock, shot clock, who has the ball and whether your shot is
  contested, on every player's sidebar.
- **Shot and pump-fake animations.** The player swings the shooting arm, a spinning copy of the
  ball rises out of their hands with a dust trail and a ring of particles at their feet; a pump
  fake lifts the ball over the head and pulls it back down without releasing it.
- **Builds a real court with one command.** `/bb court build <name> halfcourt|fullcourt` lays a
  wooden floor with painted sidelines, baselines, key, free-throw circles, centre circle and
  three-point arcs, clears the space above it, raises a pole and a 3×2 backboard at each end, adds
  two team spawns and **creates the scoring hoop with the court**, so a court can never appear
  without its hoops.
- **Menus that hide what you cannot use.** Players see Play, Shootaround, Stats, Lobby and the
  guide; staff tools only exist in the menu for players with `basketball.admin`.

## Install

1. Drop `Basketball-1.4.jar` into `plugins/` on your Folia server.
2. Start the server. `config.yml` is created automatically.
3. Open the menu with `/bb`.
4. Optional but recommended: install the [resource pack](#the-basketball-resource-pack) so the ball
   is a basketball instead of a magma cube.

## The basketball resource pack

Without a resource pack, the ball is a magma cream, which the client draws as a magma cube. This
repository ships a ready-made pack that retextures it into a basketball.

- **Download:** [Basketball-ResourcePack.zip](https://github.com/tkras51/Basketball-Plugin/raw/main/Basketball-ResourcePack.zip)
  (also attached to every release, and available in game with `/bb pack`).
- **Players:** drop the zip in `.minecraft/resourcepacks/` and enable it in Options → Resource
  Packs.
- **Servers:** host the zip anywhere over HTTPS and set `resource-pack.url` in `config.yml`; every
  player is then sent it on join. Set `resource-pack.force: true` to require it.
- **What is inside:** one 16×16 texture override, `assets/minecraft/textures/item/magma_cream.png`.
  It works on every version the plugin supports because it does not depend on item model formats.
- **Rebuild it:** `python3 resourcepack/make.py` regenerates the texture, the icon and the zip.

## How a game works

1. Players open `/bb`, pick a court type, a team size and a colour. The match starts automatically
   when both teams are full.
2. At tip-off the court is sealed and the opening possession goes to a **random player** on a
   random team, announced in chat and in the title. Only that player is given a ball.
3. The handler can shoot or drive. Everyone else has empty hands and can defend.
4. Possession changes on:
   - **a made basket** — the ball goes to the other team after a short delay,
   - **a steal** — a defender right-clicks within reach,
   - **a rebound** — whoever picks the loose ball up,
   - **a shot clock violation** — the ball goes to the other team.
5. The sidebar shows score, game clock, shot clock, ball handler and your contest state.
6. At full time the wall comes down, the scores are announced, and the court is free again.

## Shooting

1. Hold a basketball — main hand or off hand.
2. **Right-click once** to start the meter. The boss bar is red and the ruler above it shows a
   white marker sweeping from left to right.
3. **Release with right-click or left-click while the bar is green and the white marker is inside
   the green part of the ruler.** A green release is aimed dead centre.
4. **Sneak** (or sneak + right-click) cancels the shot with a pump fake: arm swing, the ball lifts
   over the head and drops back without being released.

Where you aim does not matter. Right-clicking the sky, a distant block, a wall or the floor all
start and release the shot the same way, and the ball always goes at the hoop — the hoop in front
of your crosshair if there is one, otherwise the nearest hoop on the court.

| Release | Result |
|---|---|
| Green | Perfect release. Aimed dead centre, drops through the rim. |
| Yellow | Slightly early or late. Small miss chance, still a good look. |
| Red | Way off. The shot sprays wide of the hoop. |

A defender inside `defense.contest-radius` shrinks the green window by up to 5% at each end and
increases the miss on every release, so a contested green release can still rattle out.

## Defense

- Stand close to the ball handler: your proximity is the contest, and it is shown on their meter
  and on your sidebar.
- **Right-click with empty hands** near the handler to reach in for a steal. It has a
  `defense.steal-chance` chance and a 1.2 second cooldown, and a failed swipe leaves you off
  balance for a moment.
- Get between the handler and the rim; the handler is slightly slowed while holding the ball
  (`possession.handler-slowness`), which is what makes the drive a contest rather than a race.

## The basketball item

Every ball handed out by `/bb ball`, the Shootaround menu or a match is the same custom item:

- Named **Basketball**, gold, with lore for the controls.
- Tagged in persistent data, so renaming it or swapping materials cannot fake a ball and a resource
  pack cannot break scoring.
- Stack size **1** — one ball is one item.
- Identified in inventory by `ball.material` (default `MAGMA_CREAM`, an orange ball).
- Optionally given `ball.custom-model-data` or a `ball.item-model` key for a pack of your own.

## Menus

Run `/bb` (or `/bb menu`, `/bb play`) to open the main menu. It is laid out in sections: the header
shows the lobby, the middle row is Play / Shootaround / Stats, then the lobby and the guide, then a
staff row that only exists for staff.

**Players**

- **Play a Game** — choose Halfcourt or Full Court, then a team size, then Red or Blue.
- **Shootaround** — teleport to a built halfcourt and receive a basketball. No clock, no teams.
- **My Stats** — your lifetime points and the top five scorers.
- **Lobby / Leave the Lobby** — see the current format and team counts, or leave the queue.
- **How to Play · Commands** — controls, defense, release timing, match rules and the command list.

**Staff** (`basketball.admin`, or `/bb admin`)

- **Build a Court** — halfcourt or full court, built around you.
- **Manage Courts** — every built court with its type, modes and active state. Left-click selects
  a court; shift-click opens a delete confirmation. Deleting removes the court and its hoops, but
  leaves the built blocks in the world.
- **Match Control** — start the current lobby, end a match, reset the lobby or reload the plugin.
- **Reload** — reloads `config.yml`, hoops and courts.

Staff items are not placed at all for non-staff players, and staff commands are not suggested or
listed to them.

## Commands

Alias: `/basketball`. Player commands work for everyone with `basketball.use`; staff commands are
only listed in `/bb help` and tab completion for players with `basketball.admin`.

**Everyone**

| Command | What it does |
|---|---|
| `/bb` `/bb menu` `/bb play` | Open the main menu |
| `/bb shootaround` | Teleport to a halfcourt with a ball |
| `/bb leave` | Leave the lobby |
| `/bb score` | Score, clocks and possession, or lobby status |
| `/bb stats [player]` | Lifetime points and the top five |
| `/bb pack` | Show the resource pack download link |
| `/bb help` | Command list for your permissions |

**Staff**

| Command | What it does |
|---|---|
| `/bb admin` | Open the staff menu |
| `/bb ball [player]` | Hand out a basketball |
| `/bb court build <name> <halfcourt\|fullcourt>` | Build and register a court at your feet |
| `/bb court build <name> <type> <world> <x> <y> <z> [facing]` | Build at an exact spot, or from the console |
| `/bb court list` | List courts, types, modes and the active court |
| `/bb court select <name>` | Make a court the active court |
| `/bb court delete <name>` | Remove a court and its hoops (blocks stay) |
| `/bb start [seconds]` | Start the current lobby immediately |
| `/bb stop` | End the running match |
| `/bb reset` | End the match and clear the lobby |
| `/bb reload` | Reload config, hoops and courts |
| `/bb hoop create <name>` | Advanced: add a manual hoop while looking at a block |
| `/bb hoop remove <name>` / `list` | Manage manual hoops |

## Court types and modes

| Court | Size | Hoops | Formats |
|---|---|---|---|
| Halfcourt | 15 × 15 blocks | 1 | Shootaround, 1v1, 2v2, 3v3 |
| Full Court | 15 × 29 blocks | 2 | 3v3, 4v4, 5v5 |

The lobby enforces the rules, not just the menu:

- **1v1 and 2v2** are halfcourt only.
- **4v4 and 5v5** are full court only.
- **3v3** works on either.

## Quick start (staff)

Stand at the exact centre of where the court should be, face the direction it should run, then:

```
/bb court build downtown halfcourt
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

## Configuration

`config.yml` covers:

- `ball.material`, `ball.custom-model-data`, `ball.item-model`, `ball.cooldown-ticks`,
  `ball.despawn-seconds`
- `resource-pack.url`, `resource-pack.force`
- `shooting.meter-ms`, `shooting.green-start`, `shooting.green-end`, `shooting.arc`,
  `shooting.trail`
- `hoop.radius`, `hoop.height`, `hoop.rim-offset`, `hoop.points`, `hoop.three-point-points`,
  `hoop.three-point-distance`
- `match.default-duration-seconds`, `match.shot-clock-seconds`, `match.scoreboard-title`,
  `match.seal-court`
- `possession.handler-slowness`
- `defense.contest-radius`, `defense.steal-chance`

Courts and hoops are written back into the same file by the plugin. `stats.yml` holds lifetime
points.

If the server is stopped mid-match, the invisible court wall can be left behind. The plugin sweeps
the perimeter of every registered court on startup and removes anything it finds, so a crash never
leaves a court permanently sealed.

## How scoring works

A shot is a real projectile with Minecraft gravity and drag. `ShotSolver` picks a flight time that
leaves room for the ball to rise and fall, then solves the upward launch speed so the arc passes
through the target point. The ball's flight is ticked by a task attached to the ball entity. Each
tick compares the ball's Y with the previous tick: if it crossed the rim plane downwards while
inside the ring radius, it scores. Because the rim is not built from blocks, the ball can actually
fall through it.

Points are 2 normally and 3 from beyond `hoop.three-point-distance`. Every make plays a net-swirl
animation on the hoop's own region thread and updates the scoreboard, stats and chat, then hands
possession to the other team.

## Reloading and rebuilding

- `/bb reload` reloads config, hoops and courts and restarts the rim/net particle tasks.
- Rebuilding a court with an existing name is refused. Delete it first, or pick another name.
- Deleting a court removes its `rim-1`/`rim-2` hoops. The floor and backboards are left alone, so
  you can rebuild over the same spot.
- Every build creates its hoops from scratch and drops any old `name-rim-*` hoops first, so a court
  and its hoops are always saved together.

## Folia threading notes

| Work | Thread |
|---|---|
| Ball flight, trail particles, landings, pickups | The ball entity's scheduler |
| Shot meter, boss bar, release feedback | The shooter's entity scheduler |
| Sidebar, teleports, item grants, court wall removal | Each player's own scheduler |
| Scores, match start/end, clocks, broadcasts, stats | Global region scheduler |
| Court building, court wall, rim/net particles | The court/hoop's region scheduler |
| `stats.yml` writes | Async scheduler, from a snapshot |

Courts are built inside the region that owns the centre block. On Folia, keep the build centre at
least 15 blocks away from a region border (regions are 256 blocks wide by default).

## Build

```
mvn package
```

Java 25 and Maven are required. The jar lands in `target/Basketball-1.4.jar`.
CI (`.github/workflows/build.yml`) builds it on every push to `main` and uploads the artifact.

Rebuild the resource pack with:

```
python3 resourcepack/make.py
```

## Changelog

### 1.4

- Added a **resource pack** that draws the ball as a basketball instead of a magma cube, linked from
  the README, attached to the release and available in game with `/bb pack`. Servers can deliver it
  automatically with `resource-pack.url`.
- Fixed multiplayer: **one ball, one holder**. The opening possession is a random check, and only
  the handler can shoot.
- Added **reach-in steals**, **contested shots** and a per-possession **shot clock**, so one player
  has to manoeuvre around the other.
- The court is now **sealed for the length of a match** and cleared of anyone not playing.
- The shot meter is now an **NBA 2K-style red/green bar with a white marker dragging across it**.
- Added a **match scoreboard** with score, game clock, shot clock, ball handler and contest.
- Reorganised the **GUI** into sections and moved staff tools into a separate staff menu reachable
  with `/bb admin`; staff items and commands are invisible to non-staff players.
- Clearer **shot and pump-fake animations**: bigger spinning ball, dust trail, foot ring and
  sounds.

### 1.3

- Shots fire when aiming at the sky, at a wall or at the floor.
- Pump fakes work even when the sneak click never arrives.
- Shot and pump-fake animations, and a proper basketball item.
