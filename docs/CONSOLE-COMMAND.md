# Console command action

`minecraft.console_command` dispatches one Minecraft server command on the Paper primary thread and returns bounded plain-text feedback. It uses Paper's `Server.createCommandSender` API, whose sender has the same effective permissions as the console. No Dynmap dependency or RCON connection is required.

The action is classified as `DESTRUCTIVE` because permitted commands run with console-equivalent permissions. It is disabled by default, including when upgrading an existing configuration without the new keys.

## Configuration

Merge these keys into the existing `actions` section in `plugins/Bridge/config.yml`:

```yaml
actions:
  consoleCommand:
    enabled: true
    allowedPrefixes:
      - "dynmap radiusrender"
    maxCommandLength: 1024
    maxOutputLines: 100
    maxOutputChars: 16384
```

An empty `allowedPrefixes` list denies all commands. Rules are literal command prefixes: `dynmap radiusrender` permits that exact text and arguments following a space, while rejecting `dynmap radiusrenderall`, `dynmap fullrender` and `execute run dynmap radiusrender`. Wildcards are not supported. An optional leading `/` is removed and the command label is lowercased; subcommands, argument case, quotes and internal spacing are preserved. Use single spaces in rules and requests. Aliases and namespaced labels such as `dynmap:dynmap` require their own explicit rules. Invalid rules are ignored. Bridge does not implement shell quoting, substitution or command chaining; each allowed plugin command interprets its own arguments.

Grant `minecraft.console_command` only to the intended backend through its existing `http.clients[].allowedActions` or JWT action policy. Existing wildcard action grants also cover this action once enabled. For outbound relay installations, add it to both the plugin's `relay.allowedActions` and the receiving backend's action allowlist. The existing transport, pairing, action queue and result envelope need no protocol change. A backend's product-level administrator check remains its responsibility.

Restart the server normally after installing the new JAR and configuration. Existing configuration files are preserved; Bridge does not insert these keys automatically.

## Request

Send an authenticated `POST /v1/actions` using the existing action credential:

```json
{
  "requestId": "admin.console.render.1",
  "action": "minecraft.console_command",
  "source": "admin.console",
  "command": "dynmap radiusrender world 0 0 100"
}
```

`command` is required and must be one nonempty string. Newlines, control characters, Unicode line separators, invalid command labels and unsupported fields are rejected before scheduling. Only `command` and optional `source` belong to the action payload; `requestId` and `action` are the standard transport envelope. If present, `source` must match `[A-Za-z0-9_.:-]{1,128}`. The policy is checked again on the server thread, so queued work respects a configuration revocation.

## Result and execution semantics

Example response (the feedback text depends on the installed command provider):

```json
{
  "ok": true,
  "status": "succeeded",
  "code": "ok",
  "message": "OK",
  "requestId": "admin.console.render.1",
  "data": {
    "dispatched": true,
    "output": ["Render queued"],
    "outputTruncated": false,
    "outputScope": "dispatch",
    "completedAt": "2026-10-16T00:00:00Z"
  }
}
```

`dispatched: true` means Paper found and dispatched the command. It does not prove that the command's arguments were accepted or its background work completed. A provider can return usage or an error message while dispatch still succeeds; consumers must display the returned feedback. `completedAt` marks the end of dispatch only. For Dynmap, this can acknowledge starting a render, not completing that render.

`output` contains only messages sent to this request's sender before dispatch returns. It is not a global console log: unrelated logs, direct plugin logger output and later asynchronous messages are not collected. The capture is closed after dispatch, and the result is immutable. Commands that require a player, a concrete `ConsoleCommandSender` implementation or internal server sender casts may reject Paper's feedback sender. No fallback silently executes the command a second time.

The output is plain text without Adventure styling; downstream UIs must render it as text. Output is limited by both line count and total UTF-16 character count, with `outputTruncated: true` on overflow. Configured command length is clamped to 1–4,096 characters, output lines to 1–256, and output characters to 1–32,768.

| HTTP status | Code | Meaning |
| --- | --- | --- |
| 400 | `invalid_console_command` | Missing, malformed, oversized or unsupported payload |
| 403 | `action_forbidden` | Caller lacks the action scope |
| 403 | `console_command_forbidden` | Command does not match the local prefix allowlist |
| 404 | `console_command_not_found` | Paper did not find the command |
| 500 | `console_command_failed` | Dispatch threw an exception; partial effects are possible |
| 503 | `console_command_disabled` | Feature disabled |
| 504 | `action_timeout` | Existing transport wait limit expired; scheduled work can still run |

Missing-command and dispatch-exception results retain captured feedback in `data`, including after a relay journal restart. Exceptions are returned as stable codes without their messages or stack traces. Command arguments are not added to Bridge's completion logs, but the target plugin can log its own command or output. Relay requests and results are stored in the existing execution journal and receiver action store; avoid placing secrets in commands or feedback.

Reuse the same `requestId` for transport retries. Existing idempotency returns the original result without redispatch during the retention window; it is not a permanent execution history. An interrupted relay action can return `action_outcome_unknown`. Do not automatically submit a new request ID after an unknown outcome or timeout.

API reference: [Paper Server command feedback](https://jd.papermc.io/paper/26.2/org/bukkit/Server.html#createCommandSender(java.util.function.Consumer)).

Dynmap example syntax: [Dynmap commands](https://github.com/webbukkit/dynmap/wiki/Commands#rendering).
