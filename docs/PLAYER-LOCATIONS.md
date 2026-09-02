# `minecraft.player_locations`

This built-in read-only action returns one bounded snapshot of players currently online on this Paper server. It reads Bukkit state on the server thread and does not invoke RCON or dispatch a console command.

Request:

```json
{
  "requestId": "block.player.locations.1",
  "action": "minecraft.player_locations",
  "source": "block.player_locations"
}
```

Allowed fields are `requestId`, `action` and optional `source`. Additional fields are rejected with HTTP `400` and code `invalid_player_locations_payload`.

Successful result data:

```json
{
  "count": 1,
  "truncated": false,
  "players": [
    {
      "uuid": "00000000-0000-0000-0000-000000000000",
      "username": "CurrentName",
      "world": "block16",
      "worldKey": "minecraft:overworld",
      "x": 1.25,
      "y": 64.0,
      "z": -2.5
    }
  ]
}
```

The UUID is canonical lowercase text, the username and world values reflect the current Paper state, and all coordinates are finite JSON numbers. Invalid runtime entries are omitted. `players` contains at most 5,000 entries; `truncated` is true when additional valid entries were present.

This response contains player identity and precise location data. Grant the action only to a backend that needs it, keep Bridge off the public internet, and do not proxy the response directly to untrusted clients.

Generate a new request ID for each fresh snapshot. Reuse an ID only when retrying the exact same snapshot request because Bridge may replay its cached result.
