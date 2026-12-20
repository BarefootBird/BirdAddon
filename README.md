
# Bird Addon

A general-purpose M4 mod aimed at helping players get faster runs!

[![Discord](https://img.shields.io/discord/1206694833931157514?style=flat-square&label=Discord&color=%235865F2)](https://discord.gg/QyXwYvdch6)

- Requires [Fabric API](https://modrinth.com/mod/fabric-api) and [Fabric Language Kotlin](https://modrinth.com/mod/fabric-language-kotlin)
- The compatible Minecraft version can be found on the release page
- Use `/birdaddon` or `/bird` to open the config

Bird Addon no longer needs Odin. It works with or without Odin installed

# Features
- Mob highlight
- Mob Counter Display
- Overkill Display
- Decoy helper to show you where the best spot to place decoys is
- Customizable Spirit Bear Timer
- Thorn Stun Timer
- Trajectories - Shows where mobs will lands (sheeps/cows/chickens)
- Sounds feature to quickly disable annoying sounds in m4 boss
- Rabbit Countdown to when rabbits spawn
- Render Optimizer - Reduces unnecessary entity and visual rendering in M4 boss fight for improved FPS
- Custom Titles for: Wish, Missed bows, Bow pickups, Bear spawn start, Bear spawned, and Bear killed
- Custom boss waypoints that dynamically update depending on what stage of boss you're on
- Boss Timer

# Commands

## All features
All features can be found in `/birdaddon`. Left click a feature to toggle it, right click to see its settings. Use "Edit HUD Layout" to move and resize HUD elements.

## Waypoints
Waypoints can be edited during or after a boss fight, or on the private islands of `catgirlm4` or `M4Miku`.

Command:
`/m4wp add <class> <start> <end>`
Adds a waypoint at the block you are looking at, visible only for the specified class and time window.

`<class>` The class to add the waypoint for.
- Supports  `bers`, `arch`, `mage`, `tank`, and `heal`
- Also supports aliases `b`, `a`, `m`, `t`, and `h`

`<start>` and `<end>` The time window of when the waypoint should be displayed. Useful for creating pointers or locations to stand.
- `b<number>spawn` When specified bear spawns. (example: `b2spawn`)
- `b<number>kill` When specified bear dies. (example: `b3kill`)
- `b<number>spawnstart` When the spawn timer for specified bear begins. (example: `b1spawnstart`)
- `<number>s` Number of seconds into the boss fight. (example: `30s`)
- `bossstart` The start of the boss
- `bossend` The end of the boss

`/m4wp remove` Removes the waypoint you are currently looking at.

`/m4wp export` Exports your waypoint configuration for sharing.
`/m4wp import` Imports a waypoint configuration.

# Config

Settings are saved in `.minecraft/config/birdaddon/`:
- `config.json` - feature settings and HUD positions
- `waypoints.json` - boss waypoints
- `personalbests.json` - Spirit Bear personal bests

When updating from a version that needed Odin, your settings, waypoints and personal bests are copied over from `config/odin/addons/` automatically the first time you launch. The old files are left in place.

---

## Building

One build covers every supported Minecraft version (26.3 and 26.4.1):

- `./gradlew build` builds them all
- `./gradlew :26.3:build` or `./gradlew :26.4.1:build` builds just one

The jars go in `build/libs/`.

The code in `src/` is shared by every version. Each `versions/<minecraft version>/` folder holds that version's dependency versions (`gradle.properties`) and the few source files that differ between Minecraft versions, like `compat/Compat.kt`. Each version folder must declare the same names, so the shared code compiles against all of them.

## Credits

A lot of code is adapted from [Odin](https://github.com/odtheking/Odin), used under the BSD 3-Clause License.

## Bug Reports & Feedback

For bugs, feature requests, or discussion, join the M4 Newgens Discord:  
[M4 Newgens Discord](https://discord.gg/QyXwYvdch6)
