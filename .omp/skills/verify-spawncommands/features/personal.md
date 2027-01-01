# Use a personal spawn

Players without a respawn point get an error rather than a successful teleport.

## Sub-features

- `missing` identifies an unset point.
- `set` accepts an existing point.

## How to get to it (user POV)

Enter `/myspawn` as the owner.

## Driving it with the Fabric server

Preconditions: Use the message case for the unset point and the access case for the configured one.

- **Unset.** Require result `0` and `[SpawnCommands] You do not have a personal spawn point.`
- **Set.** The access case calls `/myspawn` after revocation and expects `1`.

## Gotchas

The fixture supplies the configured point. This check does not cover setting it by sleeping.
