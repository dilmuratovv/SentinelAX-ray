# SentinelAX-ray 3.0.0

Previous release: 2.3.1. Part of the Sentinel Suite 3.0.0 release (all five plugins are 3.0.0).

## Changes

- **One Sentinel Suite layout.** All five plugins are 3.0.0 with the same main-command shape (`help`, `version`, `reload`), the same `/… version` reply (name, version, author, server, live numbers), the same prefix/colours/messages and `sentinel.<plugin>.<action>` permissions. Old permission names stay as parents of the new ones, so existing LuckPerms grants keep working.
- **Folia.** `folia-supported: true`; every task runs on the matching global, region, entity or async scheduler (the same code runs on Paper).
- **Compatibility.** Paper 1.21 – 26.4.1, Leaf, Folia; Java 21 bytecode (runs on Java 25).
- **Config.** `config.yml` gets `config-version: 3`, `debug` and a `messages:` section (`prefix`, `no-permission`, `reloaded`, …). An older file is migrated automatically on start: values you changed are kept, untouched old defaults take the new defaults, and the previous file is saved once as `config.old.yml`.
- **Main command is `/sax`.** `/sxray` stays as an alias, as do `/saxray` and `/sentinelaxray`.
- **Performance.** Default `los.max-micros-per-tick` 2000 → 1000 (only applied when you never changed the old value); on Folia each player's ore layer runs on its own entity scheduler. `los.debug` moved to the top-level `debug`.

## Commands: old → new

| Old | New |
|---|---|
| `/sxray <sub>` | `/sax <sub>` (`/sxray` is an alias) |
| — | `/sax version`, `/sax help` |
| `status`, `apply`, `reload`, `stats`, `testflag` | unchanged |

## Permissions: old → new

Old names keep working: each is a parent of its new name.

| Old | New |
|---|---|
| `sentinelaxray.admin` | `sentinel.ax.admin` (children: `sentinel.ax.status`, `.apply`, `.reload`, `.stats`, `.testflag`, `.version`, `.help`, `.alerts`) |
| `sentinelaxray.alerts` | `sentinel.ax.alerts` |
| `sentinelaxray.bypass` | `sentinel.ax.bypass` |

## Testing

`mvn clean verify` passes (unit tests, plugin.yml/config layout test, config migration tests in SentinelCommon). Folia and Paper 26.4.x were not run on a real server for this release; on Folia please watch the console after the first start and report any `IllegalStateException` about threads.
