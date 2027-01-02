# SpawnCommands

SpawnCommands is a server-side Fabric and NeoForge mod for Minecraft 26.4.1 that adds commands for world, personal and explicitly shared spawn points.

## Features

- **World and personal spawn commands**: teleport to the world spawn or your own spawn
- **Vanilla personal spawns**: personal spawn points use vanilla beds, respawn anchors, dimensions, yaw and pitch, with no second spawn system
- **Vanilla landings**: `/myspawn` and `/spawnof` land where a vanilla respawn would, at the stand-up position beside a bed or respawn anchor or exactly on a `/spawnpoint` position, and the `respawn_radius` gamerule's random spread never moves a personal spawn
- **No anchor charge**: teleporting does not use a respawn anchor charge, and if the bed or anchor is gone or obstructed the command fails instead of falling back to the world spawn
- **Persistent sharing**: spawn sharing is owner-scoped, so granting access to one player's spawn never grants access to another player's spawn
- **Safe teleports**: `/spawn`, `/myspawn` and `/spawnof` warn you and leave you in place if the spot is in lava, over the void or above a drop that would hurt you, or if blocks fill the world spawn. Repeat within 30 seconds to go there anyway. Arrival clears your previous fall by default
- **Unloaded chunks**: a world spawn in a chunk nobody has loaded still works with `/spawn`, you are told it is loading and arrive a moment later
- **Messages**: [BrainageLib](https://github.com/brainage04/BrainageLib#commands)'s style, a gray `[SpawnCommands]` prefix with a green body for success and a red body for errors, and a UI click sound on the teleport and sharing commands
- **Command help**: listed in [BrainageLib's `/brainagelib` help](https://github.com/brainage04/BrainageLib#commands) and the first-join notice, and a command only a player can use gets its "This command can only be used by players!" message from the console

## Requirements

- Minecraft 26.4.1
- Java 25+
- Fabric Loader 0.20.0+ w/ [Fabric API](https://modrinth.com/mod/fabric-api) or NeoForge 26.4.0.0-beta+
- [BrainageLib](https://github.com/brainage04/BrainageLib) 1.0.0+ and below 2.0.0 ([build instructions](docs/DEVELOPMENT.md))

## Commands

- `/spawn` - uses the server's effective world spawn, including its rotation, world border adjustment and Overworld fallback for a missing dimension. You land on top of the floor in the spawn block (farmland, a slab, a floor built over the spawn, or the top of a fence or wall just below it). If there is no room for you there, even to crawl, the command fails and you stay where you are
- `/myspawn` - teleports you to your vanilla personal respawn point
- `/spawnof <player>` - teleports you to a shared spawn, even while its owner is offline
- `/spawnshare <players>` - grants players access to your personal spawn, even while they are offline
- `/spawnshare revoke <players>` - revokes that access, also from players who are offline, and suggests the players who have access
- `/spawncommands`, `/spawncommands help` - lists these commands
- `/spawncommands config [status]` - shows every setting (operators, level 2 or higher)
- `/spawncommands config reset_fall [status|enable|disable|toggle]` - shows or changes whether arriving clears a fall (operators, level 2 or higher)
- `/spawncommands config reload` - re-reads `config/spawncommands.json` (operators, level 2 or higher)

`/spawnof` and `/spawnshare` look up offline players in the server's name cache (`usercache.json`), never through Mojang. The cache holds the players the server has seen recently and saves at most 1000 of them, so a player who has dropped out of it cannot be named until they join again. Operators can still pick online players with selectors such as `@p`. When two cached guests have the same name, `/spawnshare revoke` with that name revokes both.

## Config

`config/spawncommands.json` is created on the first launch and applies to every world. Set `reset_fall` to `false` to keep the fall you started before teleporting. This does not disable warnings about dangerous drops.

```json
{
  "reset_fall": true
}
```

In single-player you can use the `config` commands in your own world with cheats off. Command blocks and functions cannot use them.

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [Development](docs/DEVELOPMENT.md) - BrainageLib setup for local builds and GameTests
