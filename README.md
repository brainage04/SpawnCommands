# SpawnCommands

SpawnCommands is a server-side Fabric and NeoForge mod for Minecraft 26.3 that adds commands for world, personal and explicitly shared spawn points.

## Features

- **World and personal spawn commands**: teleport to the world spawn or your own spawn
- **Vanilla personal spawns**: personal spawn points use vanilla beds, respawn anchors, dimensions, yaw and pitch, with no second spawn system
- **Vanilla landings**: `/myspawn` and `/spawnof` land where a vanilla respawn would, at the stand-up position beside a bed or respawn anchor or exactly on a `/spawnpoint` position, and the `respawn_radius` gamerule's random spread never moves a personal spawn
- **No anchor charge**: teleporting does not use a respawn anchor charge, and if the bed or anchor is gone or obstructed the command fails instead of falling back to the world spawn
- **Persistent sharing**: spawn sharing is owner-scoped, so granting access to one player's spawn never grants access to another player's spawn
- **Safe teleports**: `/spawn`, `/myspawn` and `/spawnof` keep you where you are and say why if the spot is in lava or over the void, or if blocks fill the world spawn. Run the same command again within 30 seconds to go there anyway
- **Unloaded chunks**: a world spawn in a chunk nobody has loaded still works with `/spawn`, you are told it is loading and arrive a moment later
- **Messages**: [BrainageLib](https://github.com/brainage04/BrainageLib#commands)'s style, a grey `[SpawnCommands]` prefix with a green body for success and a red body for errors, and a UI click sound on the teleport and sharing commands
- **BrainageLib integration**: listed in [BrainageLib's `/brainagelib` help](https://github.com/brainage04/BrainageLib#commands) and the first-join notice, and a command only a player can use gets its "This command can only be used by players!" message from the console

## Requirements

- Minecraft 26.3
- Java 25+
- Fabric Loader 0.19.5+ w/ [Fabric API](https://modrinth.com/mod/fabric-api) or NeoForge 26.3.0.99+
- [BrainageLib](https://github.com/brainage04/BrainageLib) 3.2.0+ and below 4.0.0 ([download the latest release](https://github.com/brainage04/BrainageLib/releases/latest))

## Commands

- `/spawn` - teleports you to the world's configured spawn dimension, position and rotation, on top of the floor in the spawn block (farmland, a slab, a floor built over the spawn, or the top of a fence or wall just below it). If there is no room for you there, even to crawl, the command fails and you stay where you are
- `/myspawn` - teleports you to your vanilla personal respawn point
- `/spawnof <player>` - teleports you to an online player's personal spawn if they shared access with you
- `/spawnshare <players>` - grants the selected online players access to your personal spawn
- `/spawnshare revoke <players>` - revokes that access, also from players who are offline, and suggests the players who have access
- `/spawncommands`, `/spawncommands help` - lists these commands

`/spawnshare revoke` looks a typed name up only in the server's name cache (`usercache.json`), never through Mojang. The cache holds the players the server has seen recently and saves at most 1000 of them, so a guest who has dropped out of it cannot be named until they join again. Operators can still pick online players with selectors such as `@p`. When two cached guests have the same name, `/spawnshare revoke` with that name revokes both.

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [Development](docs/DEVELOPMENT.md) - BrainageLib setup for local builds and GameTests
