# Return to world spawn

A configured spawn can take the player into another dimension.

## Sub-features

- `travel` checks position and rotation.
- `feedback` checks the confirmation.

## How to get to it (user POV)

Enter `/spawn` in chat.

## Driving it with the Fabric server

Preconditions: The dimension case loads the destination chunk in the Nether.

- **Travel.** `/spawn` returns `1`. Check the block centre at Y 80 with yaw 123 and pitch 14.
- **Confirm.** The separate message case checks `[SpawnCommands] Teleported to world spawn.` in green after the prefix.

## Gotchas

The fixture loads the chunk first. This case does not prove delayed arrival.
