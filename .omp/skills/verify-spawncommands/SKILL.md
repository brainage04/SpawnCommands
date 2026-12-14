---
name: verify-spawncommands
description: Verify world and personal spawn travel, owner grants and guest revocation on a Fabric server.
---

# Verify SpawnCommands

## Doctor

Read `skill://verify-spawncommands/features/README.md`. Use a disposable checkout and one shell for both blocks. Require a ready node with room for the 12G GameTest gate in `~/agent-work/verify/repos/SpawnCommands.toml`. Repeat after any failure.

```bash
lib=/srv/agent-ssd1/verify-siblings/brainagelib-2.0.0/BrainageLib
test -x "$lib/gradlew" && test -x ./gradlew && test ! -e spawn.xml && nomad-heavy --status
```

## Launch

```bash
proof=~/agent-work/SpawnCommands/verify/spawn/$(date +%s)
mkdir -p "$proof"
nomad-heavy --mem 12G --checkout "$PWD" --sibling "$lib" --cleanup -- bash -ec '
  (cd ../BrainageLib && ./gradlew --no-daemon --console=plain -q publishAllPublicationsToLocalRepository)
  JAVA_TOOL_OPTIONS="-Dfabric-api.gametest.report-file=$PWD/spawn.xml" ./gradlew --no-daemon --console=plain :fabric:runProductionServerGameTest
  cat spawn.xml
' > "$proof/spawn.log" 2>&1
```

## Drive

Wait for `Started game test server`. Track the dimension, message and access cases in `SpawnCommandsGameTests.java:176-207,252-310,399-456`. The reference XML follows the build result in `~/agent-work/ui-prompts-5654/verify/SpawnCommands/spawn.log:2780-2782`.

## Evidence

Require exit zero, `required tests passed` and `BUILD SUCCESSFUL`. The log ends with the full XML. Require a self-closing `<testcase .../>` for each name:

- `spawncommands-gametest:spawn_commands_game_test_messages_use_mod_feedback_and_help_is_registered`
- `spawncommands-gametest:spawn_commands_game_test_shared_spawn_commands_enforce_grant_and_revoke`
- `spawncommands-gametest:spawn_commands_game_test_world_spawn_uses_its_configured_dimension_and_rotation`

## Cleanup

Wait for `Game test server shutting down`. Nomad cleans the mirror. Discard only the disposable checkout. Reopen `"$proof/spawn.log"` and confirm the XML survived.
