# Shake Client

[Polski](README.md) | **English**

(the mod id and config file are still `pvptricks`, so settings and keybinds are kept.)

A client-side mod for Fabric 26.3 (requires Fabric API and Java 25). The 1.21.11 version is in `legacy/mc1.21.11`. Settings: `config/pvptricks.json` or the in-game GUI.

## Screenshots

![GUI](docs/gui.png)

![Menu](docs/menu.png)

## Keys

Change them in Options → Controls → "PvP Tricks" category.

| Key | Feature |
| --- | --- |
| Right Shift | Settings GUI |
| Mouse 5 (side front) | Knockback displacement |
| V | Attribute swap |
| R | Lunge swap |
| J | Hit on fire/poison tick (on/off) |
| ' | Shield timing (on/off) |
| [ | TNT minecart under arrow (on/off) |
| Z | Lunge displacement |
| H | Crit timing (on/off) |
| U | Axe on shield (on/off) |
| ] | Stun slam (on/off) |
| . | Easy 360 (jump around a 1-3 block wall) |
| Mouse 4 (side back) | Wind charge under feet |
| O | Pearl into wind charge |
| , | Elytra swap |
| `\` | Bucket MLG (on/off) |
| Left Alt | Elytra escape |
| ` (below Esc) | Spear macing |
| Right Alt | Elytra back stab (arm) |
| = | Double tap (on/off) |
| Right Ctrl | Aim assist (on/off) |
| 0 | Auto mace (on/off) |
| F7 | Edge jump on the last tick (on/off) |
| F8 | Can I make it (on/off) |
| Home | Pearl onto bed (bedwars) |
| Num 5 | Friend: add/remove the player you're looking at |
| C | Zoom (hold or toggle) |
| K | Pearl at player |

Default keys are chosen so they don't conflict with vanilla (including F3 combos) or with mods from the Fabulously Optimized pack + femboy, wWaypoints, autosneak, freecam, zoomify.

Knockback displacement, attribute swap, lunge swap and lunge displacement have two modes:

- **a single press** arms the technique for the next hit (pressing again disarms it),
- **Shift + key** enables it permanently; the next key press disables it.

Active features are shown in the bottom-right corner of the screen (the panel can be moved, see HUD).

Right Shift opens the ClickGUI: a panel per category ("On click", "Auto", "Move", "Parkour", "Mace", "Aim", "Players", "Client"), each with modules. LMB on a module toggles it (enabled ones are highlighted in the accent color), RMB expands its settings (toggles, choices, sliders, "Show for me" and bind), MMB sets the bind right away. Modules that only work on a key (wind charge, pearl, elytra, Easy 360, pearl onto bed...) have no highlight, and LMB expands them too. Panels are dragged by the header, RMB on the header collapses it, the wheel scrolls all panels, and typing filters modules (field at the bottom). The description of the hovered element is at the bottom of the screen. In "Client" > ClickGUI: accent color (rainbow too), cosmic background behind the panels (instead of blur), background blur, cosmic main menu (sky with a planet, aurora and mountains instead of the panorama, Shake logo instead of the Minecraft title), menu size, resetting panel layout and "Classic menu" (the old tabbed GUI, same settings). Panel positions are saved in the config. The bottom-left corner of the menu has the logo (a shaking "S") with the version.

Watermark in the top-left corner of the screen: logo, "Shake Client" in the accent color and optionally version, FPS, ping and server address ("Client" > Watermark). Hidden with F3. It can be moved and resized (wheel) on the "Move HUD..." screen, like the HUD panels.

**New modules (1.15.0), no default key** (bind: MMB on the module in ClickGUI):
- **Auto sprint** ("Move"): sprints as if holding Ctrl when you walk forward and the game allows it.
- **Scaffold** ("Move"): *Legit* mode places nothing, it only holds Shift for a few ticks at a block edge so you don't fall (options: only with a block in hand, only walking backwards, Shift length). *Place* mode puts blocks from the hotbar under your feet itself, optionally sending the server a look at the block.
- **Storage ESP** ("Render"): chests, ender chests, shulkers, barrels (and optionally hoppers/furnaces) through walls, with fill and lines.
- **Item ESP** ("Render"): dropped items in their rarity color, with name and count.
- **Freecam** ("Render"): the camera flies freely (WASD, space/Shift, Ctrl faster), the player stands still and does nothing.

**1.16.0:**
- **Anti-miss** ("Auto"): an attack click into the air isn't passed to the game, so a miss doesn't reset attack charge (option: only with a weapon).
- **Fullbright** ("Render"): full brightness, with a strength slider.
- **Block ESP** ("Render"): beds, spawners, ancient debris, diamonds, emeralds through walls; chunks are scanned a few per tick.
- **Hit color** ("Render"): a hit target flashes with an outline in the accent color, and the amount of health taken floats above it.
- **Crosshair** ("Render"): custom crosshair in the accent color (length, gap, thickness, dot, outline, attack charge bar).

## Features

### Knockback displacement
Right before the attack packet the mod sends the server a rotation with a different yaw, and right after it restores the real one. The opponent flies left, right, towards you, at a custom angle or in an automatically chosen direction.

**Auto (into the void)**: on every hit the mod calculates where the target will fly for four directions (forward, left, right, towards you). It computes knockback the same way the server does (base 0.4 away from you, then the steerable knockback from sprint and Knockback, with the target's resistance), and simulates the flight tick by tick with collisions against nearby blocks (`KbAuto`). The direction that throws the target into lava or the void wins, then the one that makes it fall more than 6 blocks down past an edge. If none does that, the mod picks the one where the target lands closest to an edge, and if there's none of that either, a normal forward hit is used. The mod doesn't know the target's own movement (its keys), so a player who is strafing at that moment may fly differently.

Only the extra knockback (sprint, Knockback enchant) can be steered. The base 0.4 from the damage itself is computed by the server from positions and always pushes away from you. That's why the **Force sprint knockback** option is on by default: the mod sends a sprint start before each such hit, because the server cancels sprint after the first hit and further hits in a combo no longer have extra knockback.

### Attribute swap
In one tick: switch slot to weapon 2, attack, switch back to weapon 1. Damage and attack speed come from weapon 1, enchants from weapon 2. You must be holding weapon 1 at the moment of the hit.

### Lunge swap
Left click with any item in hand does a spear thrust with a spear from the hotbar (the mod finds it itself, preferring one with Lunge). The server computes the minimum thrust charge from the attack speed of the item you're holding, not the spear.

### Lunge displacement
The server computes the Lunge direction from the player rotation it has. Right before the thrust packet the mod sends it a different yaw, and right after the real one, so Lunge throws you left, right, backwards or at a custom angle while the camera stays still. Without a spear in hand the mod grabs one from the hotbar like lunge swap.

The thrust itself also goes in the set direction, so it doesn't hit what you're looking at. This is a movement technique, not a damage one.

### Hit on fire/poison tick
When the target is burning or has poison or wither, holding the attack button hits in sync with those damage ticks:

- **On tick** - hit right after the damage tick. The target is invulnerable then, so the hit lands without base knockback and only the knockback steered by knockback displacement remains.
- **Between ticks** - hit after invulnerability ends, with full knockback.

It doesn't bypass shields: a blocked hit is blocked.

### Shield timing
When the target has a shield, holding the attack button only hits when the shield won't block it: it's lowered, just being raised (the first ticks, depending on ping) or you're behind them. With an axe in hand or axe on shield enabled it hits right away to disable the shield.

### Axe on shield
When you hit a raised shield, that one hit is done with an axe from the hotbar: slot switch, attack and back to your weapon in one tick. The hit is blocked, but it disables the shield for 5 seconds. Other techniques armed for one hit aren't used up on that hit.

The game only disables shields with an axe for players. A mob with a shield keeps holding it.

### Stun slam
When you fall with a mace onto a player holding a shield, the mod sends two hits in one tick: with an axe from the hotbar (disables the shield) and immediately with the mace. The blocked axe hit doesn't consume the fall, so the mace lands with the full height bonus. The mace's base damage is small then (the attack isn't charged), but the server adds the full fall bonus. Works when the fall is more than 1.5 blocks.

### Crit timing
While jumping, holding the attack button or clicking during the ascent only hits when you start falling, i.e. when the hit will be a crit. On the ground you click normally.

The **Drop sprint for hit** option (on by default): the server doesn't give crits while sprinting, so the mod turns sprint off right before the hit and back on right after. This is mutually exclusive with forced sprint from knockback displacement: such a hit is a sprint hit, not a crit.

### TNT minecart under arrow
After a shot from a Flame bow the mod calculates where the arrow will land and places a rail and a TNT minecart there. The burning arrow detonates the minecart. Rails and the minecart must be on the hotbar, and the spot within reach (about 4.5 blocks), so you shoot into the ground close to yourself.

### Easy 360
A parkour jump around a wall from a short run-up (e.g. 2 blocks of run-up, a wall in the way, landing behind it). Stand on the run-up facing the wall and press `.`. The mod finds the wall in front of you (1-3 blocks away, at foot or head height) and measures its length: 1, 2 or 3 blocks. The landing is the block right behind the wall, at the same height or up to 2 blocks lower. The path is computed in the background from where you stand (tick-by-tick player movement simulation, `JumpSim` + `NeoPlanner`), so the game doesn't stutter; for a longer wall the computation takes up to 1.5 s and you need to stand still. Then the mod rotates the camera itself and holds W, sprint, strafe and jump. After landing it releases the keys. You set the side to go around in the GUI (auto, left, right).

The planner samples random paths and refines the ones that almost worked. In offline tests (1-3 block run-up) the neo around 1 and 2 blocks worked every time. Around 3 blocks on flat ground it didn't find a path in any of millions of attempts: the game physics doesn't allow it. With a landing 2 blocks lower it always works, and 1 block lower only sometimes.

When the mod doesn't find a path or the in-game movement diverges from the computed one by more than 0.1 block (ice, slime, effects, lag), the jump is aborted with a message. Pressing again also aborts (including during computation).

### Edge jump on the last tick
F7 key or GUI ("Parkour"). When you run off a block edge, the mod presses jump exactly on the last tick when the game still counts you as standing. The game checks the ground before horizontal movement, so the first tick with your feet past the edge is the last moment to jump. That's the longest jump from a given run-up, without guessing the timing. By default it only works while sprinting, so normally walking off a block still drops you. It doesn't jump when going down stairs and slabs (a drop below 0.6 block), in water, on a ladder, while sneaking, or when you're holding space yourself.

### Can I make it
F8 key or GUI ("Parkour"). The block you're looking at (up to 12 blocks) gets a colored outline on top (visible through blocks), the foot path is shown in the world, and a short label appears under the crosshair. The mod simulates three ways:

- **green** - you'll make it jumping right away,
- **yellow** - you'll make it after a run-up from where you stand: run straight at the block and jump on the last tick before the edge (with edge jump the mod does that itself),
- **orange** - only with full sprint momentum, so back up for a longer run-up,
- **red** - not possible with a normal jump; the label shows how many blocks are missing.

The simulation treats every block with collision as a full cube and doesn't know ice, slime or effects. It assumes running straight at the block's center, without 45 strafe.

### Pearl onto bed (bedwars)
Home key. Look roughly towards the bed (up to 30° from the crosshair, up to 90 blocks) and press: the mod throws a pearl from the hotbar in one tick. Holding the key first shows a preview (path, target outline, a square where you'll stand, and the chance under the crosshair), and the throw happens on release. With the "Show" option the camera swings to the throw angle and back, and the hand and hotbar show the pearl.

**Where a pearl really takes you.** The game doesn't teleport you to where the pearl hit, but to where the pearl was at the start of the tick in which it hit. For a flat throw that's even more than a block before the impact point and up to half a block above it. The mod aims with that point: for each angle it computes the flight tick by tick like the server, takes the teleport point and checks what you'll stand on when you fall from it (0.6 × 0.6 hitbox). Angles where you stand on the target are kept.

**Spread.** The server adds a small random deviation to every throw that can't be turned off. That's why the mod checks candidates with throws including such a deviation (256 each for the best ones) and picks the angle after which you most often stand on the target; that chance is shown in the preview and after the throw. A flat path is short and spread barely affects it, but it comes down almost horizontally, so it easily flies over the bed or lands just before it. A high arc flies for several seconds but comes down steeply. Path in the GUI: auto (higher chance, faster if equal), flat or high.

Once the pearl is in flight, the mod knows its real velocity (with spread) and immediately says above the hotbar whether you'll stand on the target or the spread pushed it aside.

Target (GUI):

- **onto bed**: exactly on the bed, and when it's covered, on top of the cover above it,
- **block in front of bed**: the block next to the bed on your side,
- **bed or block in front of it**: either of them; the mod throws flat so that the side of the bed (or cover) stops the pearl if it flies too far. This is the most reliable mode.

Chances from simulation (1.21.2+ physics, flat terrain, you and the bed at the same height; 10,000 random throws per setup):

| Distance | Onto bed | Bed or block in front of it |
|---|---|---|
| 4 blocks | 100% | 100% |
| 12 blocks | 96% | 100% |
| 18 blocks | 63-69% | 99-100% |
| 30 blocks | 66-78% | 98-100% |
| 45 blocks | 69% | 92% |

You can't get more onto the bed itself from far away: the flat path has a vertical window of about 0.3 block on the last tick, and the high arc flies over 4 s and spread pushes it 0.6 block on average. Getting closer helps, or throwing from above (from 8 blocks higher, 18 blocks from the bed: 98%).

Right before the throw the mod sends the server just the rotation. A 1.8 server takes the throw direction from it, and newer ones after such a packet don't add your movement to the pearl, so a throw while running flies the same as from standing.

**Server physics** (GUI): servers compute pearl flight in three ways: from 1.21.2 drag first, then movement; 1.9-1.21.1 movement first; 1.8 (via ViaVersion) like 1.9, but the pearl starts 0.16 block to the right, from higher eyes when sneaking, and also stops on grass or torches. On long throws the difference is 1-2 blocks. In auto mode the mod detects the physics from each of your pearls, including ones thrown manually: it compares the spot it took you to with the flight computed both ways and remembers the result for the server. Before the first pearl on a new server it computes like 1.21.2+ (or like 1.8 when the world has the old 0-255 height). On 1.9-1.20 servers a pearl thrown while jumping also gets the velocity the server computed for you, so there it's best to throw while standing on the ground.

### Wind charge under feet
Mouse 4 throws a wind charge from the hotbar straight down and, if you're on the ground, jumps right away. All in one tick, and you return to your slot.

### Pearl into wind charge
The O key throws a pearl, and after the set number of ticks a wind charge in the same direction: straight up or where you're looking. The wind charge flies at a constant speed, the pearl slows down. When the wind charge overtakes it, the pearl hits it and teleports you to that spot in the air, without waiting for it to fall. A bigger gap means a farther meeting point.

### Elytra swap
The `,` key swaps the elytra with the chestplate or vice versa. An item from the hotbar is equipped with right click (like manually), and from the rest of the inventory by clicking slots.

### Bucket MLG
Toggled with `\` or in the GUI ("Auto"). When you fall from a height that would hurt (after a mace hit, from elytra, from a cliff), right before the ground (1-2 ticks before landing) the mod pours water from a hotbar bucket under your feet, aiming at the top of the block you'll land on. Water cancels fall damage. 2 ticks after landing the mod picks it back up with the empty bucket. With preview the camera looks down like a manual MLG.

Doesn't work in the Nether (water evaporates), when you're already in water, when landing on slime, hay or powder snow, or with slow falling. With a very fast fall (dozens of blocks) the ground may still be out of reach (4.5 blocks from the eyes) on the last tick and the water won't make it in time; a manual MLG has the same limitation.

### Elytra escape
Left Alt: one sequence spread over consecutive ticks. Wind charge under feet with a jump, on the next tick chestplate swapped for elytra (like the M key, from the hotbar or inventory), after the set number of ticks (GUI, default 5) the elytra opens and a firework from the hotbar fires in the direction you're looking. After landing (on the ground or in water) the chestplate goes back.

Pressed in the air it skips the wind charge: immediately elytra, open and firework; during flight it gives another firework. Pressing again before opening aborts (the chestplate still returns after landing). Needed: a firework on the hotbar, elytra in the inventory, and from the ground also a wind charge.

### Double tap (two totems)
The `=` key or GUI ("Auto"). When you fall with a mace onto a target, in one tick the mod first hits with a sword from the hotbar (an axe if there's no sword), and right after with a mace slam. If the sword kills, the target uses a totem. A second hit during invulnerability deals the excess over the first, and the server adds the full mace fall bonus. That's why the mace pierces the totem absorption and pops the second totem or kills before the target can equip a new one. When the target has a raised shield, stun slam takes priority.

Cost: the mace's base damage is small then (the attack isn't charged), the height bonus is what counts. In a test, an 8-block fall onto a player with totems in both hands popped both totems, and without double tap only one.

### Auto mace
"Mace" page, toggle on key 0. When you fall from a height at which the mace gets a bonus (more than 1.5 blocks of fall), the mod hits the nearest target within reach with the hotbar mace by itself (players take priority, players in creative and your team are skipped). The hit happens on the last tick the target is still in reach, i.e. with the longest fall. Once per fall. After the hit, what you were holding goes back to your hand.

- **Wind charge after** (on by default) - one tick after the hit, a hotbar wind charge under your feet to launch you up for another slam.
- **Players only** - doesn't hit mobs.

Auto mace doesn't work during elytra flight (the server cuts the fall during flight, so there would be no bonus anyway). For attacking from flight there's back stab.

### Chestplate on mace hit
"Mace" page, on by default. When you hit with a mace (manually, via auto mace, double tap or spear macing) and you're wearing an elytra, right before the hit the mod puts on a chestplate from your inventory (hotbar or the rest of the inventory). The swap packets go before the attack packet, so the server already sees the chestplate at the hit. In back stab with elytra reopening enabled, the elytra stays.

### Spear macing
The `` ` `` key. From the ground: wind charge under feet with a jump. In the air: a Lunge spear thrust towards the target, then during the fall a mace slam from the hotbar on the last tick the target is in reach (the later, the bigger the bonus). The mod computes how far the dash will carry you in the time left until falling to the target's height, and only thrusts when you'll land above the target, not past it (Lunge III from the very peak would throw you a dozen or so blocks). The target is the one under the crosshair or the nearest in front of you; players take priority. Needed: a spear and mace on the hotbar, and from the ground also a wind charge.

### Elytra back stab
Right Alt arms the technique. You fly on elytra towards the target, and at the right moment the mod closes the elytra, turns you to the target and hits with the mace. While gliding the server cuts the fall to 1 block every tick, so diving alone gives no mace bonus. Only free fall after closing the elytra counts. That's why every tick the mod simulates the fall path "if I closed now" and closes the elytra as early as possible such that this path still passes within reach of the target. The hit lands on the last tick in reach. If the fall would never reach, the mod still hits at the last moment of the flyby, but with a small bonus. The **Resume flight** option: after the hit the elytra opens again.

### Aim assist
"Aim / HUD" page in the GUI, toggle on Right Ctrl. The camera rotates every frame the same way mouse movement does, so it looks like manual aiming.

- **Assist** - when the crosshair slides off the opponent's hitbox, it's pulled towards it. On the hitbox nothing happens and you aim yourself. By default only while holding (or just having clicked) attack.
- **Aim for me** - the crosshair sticks to the target's chest by itself.
- **Strength** (1-100%): in assist, how strongly it pulls; in "aim for me" mode, how smoothly it reaches the target (100 = instantly).
- **Range**, **field of view**, **players only**. The mod doesn't aim through walls, at players in creative or at your team.

On servers with an anticheat, smooth assist mode with low strength is the least visible. "Aim for me" at 100% rotates the camera in jumps and is easy to detect.

### HUD: enabled list and keybind panel
There are two panels on the "Aim / HUD" page:

- **Enabled list** (on by default, bottom-right corner) - what is currently enabled or armed.
- **Keybind panel** (off by default, left side) - `[key] feature` for each PvP Tricks keybind. A feature that's enabled or running is shown in green. Features without an assigned key are skipped, and changing a bind in Options shows up in the panel immediately.

The **Move HUD...** button opens the panel editing screen:

- **left button** - drag a panel,
- **mouse wheel** over a panel - bigger/smaller (50-200%),
- **right button** on a bind - hides it from the panel (on the editing screen it stays crossed out, clicking again restores it); "Show hidden binds" restores all,
- buttons toggle panels on and off, and "Default positions and size" restores the initial layout.

A panel sticks to the nearest edge: at the right edge text is right-aligned, at the bottom edge the panel grows upwards. That way it stays in place after the window is resized. Positions are saved in the config.

### Pearl landing spot
Enabled in the GUI on the "Move and view" page. Drawn every frame with lines in the world.

- **Before the throw** (pearl in hand): a turquoise path line for the current aim (with your movement) and a circle at the landing spot, with the distance under the crosshair. The server randomizes the spread of each throw (up to 0.017 on each direction axis), so there's no exact point before the throw: typically the pearl lands about 0.5 block from the center, up to 2 blocks on a long throw. The circle's radius is computed from that spread for the given throw and contains about 9 out of 10 throws.
- **After the throw**: your pearl gets an orange path and circle, computed once from the position and velocity it spawned with (already with the randomized spread). This is the exact landing spot.

The marker is visible through blocks too; on a wall there's a square instead of a circle. The mod doesn't predict hitting a player or mob on the way, or blocks placed during flight.

### HP above players
The mod adds other players' HP to the name above their heads (20 = full health), and absorption in gold. The color changes from green through yellow to red. Some servers send fake HP for other players, and then the number is wrong.

### Player ESP
"Players" page. Other players are visible through walls; each element has its own toggle:

- **Hitbox box** - a box around the player.
- **Silhouette outline** - the same effect the game uses to draw glowing; you see the model shape, not just a box. The mod computes the list of glowing entities once per tick, because the outline is also checked by the EntityCulling mod from another thread, and as a bonus it doesn't hide players behind walls.
- **Line from crosshair** - from your eyes to the player's center.
- **Label** - name, HP and distance under their feet; beyond 12 blocks it grows with distance so it stays readable.

Everything is drawn over the world, so it's visible through blocks. **Range** 8-256 blocks. Color: "Team" uses the scoreboard color (red without a team), "Health" goes from green through yellow to red. Friends are always light blue, regardless of mode. Players in creative and spectators aren't shown.

### Friends
A list of people the mod doesn't attack. "Players" page → **Friend list (N)...**: add by name in the field at the top or by clicking a player from the server list. Faster in game: **Num 5** while looking at a player (pressing again removes). Added players stay in the config, even when they're not on the server.

- A friend has a **light blue star** before their name above their head.
- **Hits don't go out** - the hand swings, but the server doesn't get the attack packet. A spear thrust doesn't go out when a friend is in its line.
- **Aim assist**, **auto mace** and air hits skip friends.
- In **ESP** they're light blue.

It doesn't protect from area damage (sword sweep, explosions) or arrows. The main "Enabled" toggle turns protection off for a round but keeps the list - useful when you're playing against each other.

### Preview
Techniques happen in one tick, so normally you see nothing of them. Preview makes it look on your side as if you were doing them yourself. On the "Preview" page each mode has its own toggle:

- **Knockback displacement, lunge displacement** - the camera swings to the angle the server got and comes back like after a flick. It's only visual: the crosshair and movement direction stay where they were.
- **Double tap, spear macing, back stab** - the hand and hotbar show the sword, spear or mace, and the camera turns towards the thrust and target.
- **MLG, elytra escape** - the camera swings down (to the water / at the wind charge), and the hand and hotbar show the bucket, wind charge, elytra and firework.
- **Attribute swap, lunge swap, axe on shield, stun slam, TNT minecart, wind charge, pearl, elytra** - for 6 ticks the hand and the hotbar frame show the item the mod switched to, with the normal item switch animation.
- **Hit on tick, shield timing, crit timing** - a label under the crosshair says what the mod is waiting for.

### Shake Client 1.17.0: new modules
- **Auto totem** (Auto): when there's no totem in the offhand, moves one from the inventory (optionally only at low HP).
- **Auto pearl** (Move): on a key or automatically at low HP throws a pearl to a safe spot away from the opponent.
- **Bridge assist** (Move): when backing up with a block in hand and looking down, smoothly sets the camera onto the block face for bridging.
- **No render** (Render): no fire on screen, water overlay, pumpkin, hurt camera tilt, optionally explosions and the totem animation.
- **Cosmic sky** (Render): at night in the Overworld the sky is drawn with a custom shader (like in shaderpacks): twinkling stars appearing one by one at dusk, the Milky Way with dust lanes, nebulae in accent colors, a ringed planet, a moon with craters and the game's phases, an aurora high above the terrain, rare meteors and showers, and a navy sky. In the End, instead of the game's sky, a black hole with a rotating accretion disk and gravitational lensing of starlight (above the main island, looking from spawn), also visible during the dragon fight, when the game normally hides the sky in fog. The Milky Way is computed once by a background thread.
- **HUD panel**: keystrokes with CPS, potion effects, inventory, coordinates (with Nether conversion) and a combo counter. Each panel can be moved in "Move HUD" (scroll resizes, right click toggles).

### Shake Client 1.20.0: zoom, triggerbot, pearls at players
- **Zoom** ("Render", C key): zooms the view by the set factor (2-30×). Key mode: hold or toggle. Zoom animation (can be disabled, duration 0-1000 ms). The mouse wheel during zoom zooms in and out (from 1×, no upper limit) instead of changing slots, and the current zoom is briefly shown under the crosshair; optionally it's kept for the next zoom. Mouse sensitivity decreases with zoom. While F3 is held, zoom doesn't react (F3+C is a game combo).
- **Triggerbot** ("Aim", no default key): when the crosshair is on an opponent and the attack is charged (threshold 50-100%), the mod clicks attack itself, optionally with a random 0-6 tick delay. The click goes the same way as a mouse click, so knockback displacement, swaps, crit and shield timing and friend protection all work with it. Skips your team, players in creative and armor stands; options "Players only" and "Only with weapon".
- **Pearl at player** ("Move", K key): takes a pearl from the hotbar and throws it so that you land next to the player under the crosshair (or the one closest to the crosshair, up to 25° and 80 blocks). *Lead* mode computes where the player will be when the pearl lands (their velocity from the last ticks times flight time, a few iterations) and adds the set lead (0-6 blocks); *auto* only leads when the player is moving away from you. The mod compares the teleport point (the pearl's position at the start of the impact tick), and before the throw sends just the rotation like pearl onto bed, so a throw while running flies like one from standing.
- **Pearl chase** ("Move", no default key): when an opponent throws a pearl, the mod knows its start and velocity (with spread) from its spawn packet, computes where it will take them, and immediately throws your pearl as close to that spot as possible. Settings: range, accuracy (only throws when you'll land at most that many blocks from them) and delay. Skips friends and your team. 1.8 servers don't provide the pearl's owner, so it doesn't work there.

Pearl flight in both modules is computed with 1.21.2+ physics (drag first, then movement), without server spread; on 1.8-1.21.1 servers a long throw may land 1-2 blocks off.

### Shake Client 1.21.0: crystals, anchors, cobwebs, defense and commands
All new modules start turned off and without a key.

- **Auto crystal** ("Auto"): three separate switches. *Detonate crystals* (the only one on by default) hits a crystal right after you place it. *Place crystals* puts them on obsidian or bedrock where they hurt the nearest enemy most. *Place obsidian* adds obsidian when there is no good one next to the target. "Only my crystals" skips other people's. Damage is computed like on the server (exposure, difficulty, armor, protection), and the mod won't detonate if the blast would kill you. A totem doesn't count.
- **One-key anchor**: one key places an anchor, charges it with glowstone and detonates it, with the same self-kill protection. Does nothing in a dimension where anchors don't explode (the Nether).
- **Cobweb trap**: the key places a cobweb where the target is about to be (their movement + ping). Separate "Auto after a hit" switch.
- **Anti-web**: pours water from a bucket when you are in a cobweb, then picks it back up. Doesn't work in the Nether.
- **Auto shield**: raises the shield against mace drops and arrows. Uses the off hand, or the hotbar when a totem is there. A shield only covers your front, so without "Turn the camera to the threat" it goes up only when you already face it.
- **Auto refill**: tops up pearls, wind charges and golden apples on the hotbar from your inventory without opening it.
- **Auto gapple**: eats a regular apple below the HP threshold, an enchanted one at very low HP. Waits at most half a second for your charged hit.
- **Mace alarm**: arrow, sound, time to impact and estimated damage when someone with a mace is above you.
- **Kill effect**: an effect and a caption (such as "Name ✿ x3") after killing a player. Styles: cherry blossom, black hole, lightning, ice, supernova or random. Since 1.26.0 it also recognises kills from server messages.
- **Auto armor**: puts on the best armor from your inventory and replaces nearly broken pieces.
- **Block clutch**: catches you with a block when you fall off a bridge or into the void, and places something soft before you land.
- **Bow aim marker**: a dot where you have to aim to hit a running player.
- **Armor durability**, **Target HUD**, **Cooldowns** ("HUD"): three PvP panels.

**Chat commands** (prefix `;`):

| Command | What it does |
| --- | --- |
| `;bind list` | all of the mod's binds |
| `;bind set <key> <module>` | sets a key; never overwrites a taken one |
| `;bind del <module>` | removes a key |
| `;toggle <module>` | turns a module on or off |
| `;set <module> <setting> <value>` | changes a setting, e.g. `;set gapple hp 8`; shows the current one without a value |
| `;profile save/load/del <name>`, `;profile list` | sets of module settings |
| `;profile server <name>` | profile loaded by itself on this server (`off` disables it) |
| `;friend add/del <name>`, `;friend list` | friends |
| `;prefix <character>` | changes the prefix |
| `;help` | command list |

A message starting with the prefix is not sent to the server by itself, including `;)`: an unknown one is only sent by the **[send]** button (since 1.23.0). Keys: `x`, `f7`, `rshift`, `mouse4`, `num5`, `[`.

**Other module names**: the menu search and the commands also know common names, for example the edge jump is also `parkour`, `parcour`, `auto parkour` and `edge jump`, and aim assist is `aim`, `auto aim` and `aimbot`. Accents, spaces and letter case don't matter.

### Shake Client 1.22.0-1.23.0: chat log, command suggestions and profiles
**Chat log** (client panel, starts turned off and without a key) saves everything that shows up in chat to txt files, with date and time. Turn it on once: it keeps working after restarting the game until you turn it off.

- Every stay on a server is a separate file, e.g. `play.server.com-31-12-2026-1.46-31-12-2026-2.44.txt` (server, start, end). Moving between modes of a server network doesn't split it. The end time moves while you play, so it is right even after a crash.
- Set the **folder** in the module, under "Folder: ...": just a name is a folder inside the game folder, a full path and `~/chat` work too. If not set, it is `chat` in the game folder.
- Color codes are removed, and further lines of one message are indented. If writing fails, the mod says so in chat. Old files are never deleted.
- The files also contain private messages, so be careful who you send them to.

**Suggestions after `;`**: a list like after `/`, with commands, modules (also by their other names), free keys, settings, names and profiles. Tab completes, arrows select, Esc hides. Enter picks a suggestion, and runs a finished command.

**Typos**: `;toggle crystl` answers "Did you mean [Auto crystal]?" and one click fixes it. An unknown command such as `;3` comes with a **[send]** button that sends it as a normal message. The chat stays open then.

**Profiles** hold the settings of all modules (files in `config/pvptricks-profiles`). They don't include the look of the menu and HUD, friends, the chat log or keys. After leaving a server with its own profile the settings stay as they are in it.

**Taken key**: the menu says who uses it and only sets it on the second press. A key shared by two binds is red in the module settings.

### Shake Client 1.27.1: aiming during Freelook
Aim assist and Bridge assist now also work while Freelook is on. They turn the character, and the camera keeps orbiting the way your mouse moves it. The target is picked by where the character looks, not the camera, so you can look behind and the character won't turn around. WASD works relative to the character, so your running direction changes with it.

### Shake Client 1.27.0: PvP HUDs, auto armor, block clutch and bow aim marker
Everything is off by default and has no keys assigned.

**Three HUD panels** (move and scale them in the HUD editor):
- *Armor durability*: what each piece has left, in percent or points, stacked or side by side. Below a threshold the piece blinks and you hear one sound.
- *Target HUD*: HP, armor, held items, distance, HP difference and a counter of popped totems.
- *Cooldowns*: seconds until the next pearl, wind charge, shield and so on.

**Auto armor** puts on the best armor from your inventory without opening it, one piece at a time. It leaves elytra and Curse of Binding items alone. If the server undoes the change three times in a row, it pauses for 10 seconds.

**Block clutch** has two parts. *Block under your feet* predicts your path and places a block (or a few) from the nearest wall. *Soft landing* places slime, powder snow, hay, honey, vines or a cobweb just above the ground, in the Nether too. Shift turns catching off, and with a mace in your hotbar it only catches you above the void.

**Bow aim marker** shows where to aim so the arrow and the target meet in the same place. A green dot means you will hit, a grey one that something blocks the path. It assumes the target keeps running the same way, so a sudden turn can still fool it.

**Kill effect styles**: black hole, lightning, ice, supernova and random, next to the cherry blossom.

### Shake Client 1.26.0: new kill effect
**Detection.** PvP servers can heal or teleport the loser in the same instant, so the game never saw them at 0 HP and the effect didn't fire. A kill now also counts when the server mentions it in chat, the action bar or a title ("you defeated X", "X was killed by you", "You killed X"), shows only the death animation, or a wounded opponent suddenly vanishes. Bow, spear and explosion hits count too. One kill gives one effect, and the streak resets when you die.

**Look.** Custom graphics instead of Minecraft particles: a cherry blossom opens on the ground, and a flash and a beam of light throw out sparks and petals that swirl and settle on the floor. The graphics card does it all in one draw per effect, so a kill no longer loads the game with hundreds of colliding particles.

The **Show effect** button in the module settings plays it without a kill.

### Shake Client 1.25.0: Freelook
**Freelook** ("Render", no default key): the camera orbits your character while it keeps looking where it was. WASD works relative to the character, so you can run forward and look behind. Aim and hits stay with the character too, and the server sees no rotation. Turning it off brings back the previous view.

The **Key** setting: *both* (a short click turns it on for good, holding works until you let go), *hold* or *click*. Since 1.27.1 aim assist and Bridge assist also work while the camera orbits.

### Shake Client 1.24.0: triggerbot for 1.8 PvP
The triggerbot now has a **Mode** setting:

- **1.9+** (default): as before, one click when the attack is charged.
- **1.8 spam**: while the crosshair is on an enemy, it keeps clicking at the set rate and ignores the attack charge.
  - **CPS** (1-20): average clicks per second.
  - **Intervals** (±0-50%): how uneven the clicks are. Hovering shows it in milliseconds, e.g. 12 CPS and ±25% is 63-104 ms. 0 = always even.
  - Crit, shield and fire timing don't hold clicks back in this mode.
- **Only with LMB** (both modes, off by default): clicks only while you hold the attack button.

From chat: `;set triggerbot mode 1.8`, `;set triggerbot cps 14`, `;set triggerbot intervals 30`. Clicks of the 1.8 mode count towards the CPS in the keystrokes panel.

### Proxy: the server does not see your IP
The game connects to the server through a **SOCKS5** proxy, so the server sees the proxy's IP instead of yours. The **Proxy** button is in the corner of the server list, and in ClickGUI in the client panel. Enter the address as `host:port`, the login and password (if any), click **Test proxy** and turn it on. You can also paste everything at once: `host:port:login:password` or `socks5://login:password@host:port`. You need your own proxy, the mod does not provide one.

- **Joining a server**, the **server list ping**, **server resource packs** and Mojang services (**login, skins and Realms**) go through the proxy.
- If the proxy is down, the game does not connect and shows the reason. It never falls back to a direct connection. Skins will not load either.
- Turning it on takes effect the next time you join a server. While a connection goes through the proxy, the HUD list shows "Proxy".
- Not proxied: local network (LAN), DNS lookups, links opened in the browser, Realms world downloads and uploads, and whatever the launcher does (such as signing in to the Microsoft account). Other mods with their own connection (such as voice chat or update checks) also bypass the proxy.
- A server with `prevent-proxy-connections=true` compares the IP you join from with the Mojang login IP. Both go through the same proxy, so they match, unless the proxy changes its IP on every connection.
- The data is in `config/pvptricks-proxy.json`, with the password in plain text. Do not send that file to anyone.

## Building and tests

```
./gradlew build                                  # build/libs/pvptricks-1.27.1.jar (Minecraft 26.3)
./gradlew build -Pminimal                        # build/minimal/libs/pvptricks-minimal-1.27.1.jar
```

**The minimal version** (`-Pminimal`) is the same mod without the cosmic sky, the cosmic ClickGUI background and the cosmic main menu (their settings are gone too). ESP skips whatever is off screen, and the pearl path, the jump check, the watermark and the HUD panels are computed less often than every frame. All other features and the config are shared. Keep only one of the two files in `mods`. In this variant files from `src/minimal` replace the files at the same path in `src/main`, so a change to such a file has to be made in both places.

Since 1.19.0 the main code targets Minecraft 26.3 (unobfuscated game, Mojang names, Loom `net.fabricmc.fabric-loom` without remapping). The real-client test (`src/gametest`) stayed on version 1.21.11: `cd legacy/mc1.21.11 && ./gradlew build` builds that version, and the test description below applies to it.

The cosmic sky shader can be checked without the game using the same compiler as 26.3 (shaderc to SPIR-V):

```
java -cp <lwjgl-3.4.3.jar>:<lwjgl-natives>:<lwjgl-shaderc-3.4.3.jar>:<shaderc-natives> tools/ShaderCheck.java <minecraft-26.3.jar> src/main/resources/assets/pvptricks/shaders/core/cosmic_sky.vsh src/main/resources/assets/pvptricks/shaders/core/cosmic_sky.fsh
```

### Tests (version 1.21.11)

```
cd legacy/mc1.21.11
xvfb-run -a ./gradlew runClientGameTest          # test in a real client, no window on screen
xvfb-run -a ./gradlew runClientGameTest -PtestOnly=shield,kb   # only selected scenarios
```

The test (`src/gametest`) launches the client with the mod in a flat test world, presses real keys and measures on the server side: knockback direction, hit timing relative to fire ticks, shield blocking, swap damage, lunge and its direction, crits, disabling shields with an axe, stun slam, minecart explosion, auto direction choice at an edge, MLG, elytra escape, double tap, auto mace (with chestplate and wind charge), spear macing, back stab, aim assist and dragging HUD panels with the mouse. The report goes to `build/run/clientGameTest/pvptricks-test-report.txt`. Scenarios: `gui`, `hud`, `kb`, `tick`, `shield`, `swap`, `lunge`, `ldir`, `crit`, `axe`, `cart`, `void`, `mlg`, `escape`, `dtap`, `automace`, `spearmace`, `backstab`, `aim`.

The shield tests in the `axe` scenario hit a server-side player without a connection, because an axe only disables shields for players.

The test deliberately slows the game to 5 ticks per second. On a slow computer a frame takes longer than a tick and the test server then stops loading chunks.
