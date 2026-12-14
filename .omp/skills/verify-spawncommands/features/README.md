# SpawnCommands verification map

Launch `skill://verify-spawncommands` once with BrainageLib at the `ci_prepare_siblings` revision in the root `gradle.properties`. The server creates separate embedded players per case. Keep the command, result and corresponding XML name together. Report client rendering and sound separately. The server checks messages, not how a client draws them.

## Features

- Return to world spawn: `skill://verify-spawncommands/features/world.md`
- Use a personal spawn: `skill://verify-spawncommands/features/personal.md`
- Grant and revoke guest access: `skill://verify-spawncommands/features/share.md`
