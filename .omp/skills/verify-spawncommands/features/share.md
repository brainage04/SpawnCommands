# Grant and revoke guest access

An owner can let another player visit and withdraw access later.

## Sub-features

- `grant` admits the guest once.
- `revoke` prevents another trip.

## How to get to it (user POV)

Use `/spawnshare SpawnGuest`, `/spawnof SpawnOwner` and `/spawnshare revoke SpawnGuest` with both players online.

## Driving it with the Fabric server

Preconditions: The access case uses unique tags and operator selectors for its two players.

- **Grant.** Check denial without movement before sharing. Grant twice for results `1` then `0`. The guest now reaches the owner point at yaw 75 and pitch 12.
- **Revoke.** Expect `1` for revocation. Another visit returns `0` without moving the guest.

## Gotchas

The message case uses the named players. Selector checks do not prove offline name lookup.
