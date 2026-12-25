# SentinelAX-ray 3.0.1

Previous release: 3.0.0. SentinelAC has no changes and stays at 3.0.0.

## Changes

- **`sentinel.ax.bypass` is no longer part of `sentinel.ax.admin`.** Operators and admins are now protected against and checked like everyone else. Grant `sentinel.ax.bypass` explicitly to whoever needs it.
- **Paper builds without a working engine are reported.** Early 26.3 builds (seen on build 16, alpha) ship Paper's anti-xray classes but never call them. The plugin used to report "config applied" there; now it warns in the console and tells admins on join. Only the ores in `los.blocks` are hidden on such a build: update Paper.
- **`/sax reload` applies `los.blocks` and `los.enabled` at once**, sending the real blocks where needed.
- **Mining analysis** uses the same list of hidden blocks as the line-of-sight layer and records both halves of a bed.
- **Memory.** Last-seen data is dropped together with its chunk.

## Upgrading

No config change is needed; check who has relied on the admin permission for the bypass.

## Testing

`mvn clean verify` passes. The signed Paper jars and SentinelAC 3.0.0 were run together on a real Paper 26.3 server (build 205) with protocol bots; the same code also ran on build 16. Paper 1.21.x and Folia were not run for this release.
