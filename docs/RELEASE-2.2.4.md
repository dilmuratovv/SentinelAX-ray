SentinelAX-ray 2.2.4: no main-thread stalls from `/sxray stats` and the mining monitor.

- **`/sxray stats <player>` with an unknown name** asked Mojang for the name on the main thread and froze the server
  until the answer came. The player is now looked up online and in the server's user cache only; a name that never
  joined gets "unknown player".
- **The mining monitor could load a chunk on the main thread.** When the ore layer is off, the check for "was this ore
  hidden" read the six blocks around a mined ore, and a neighbour in an unloaded chunk was loaded synchronously. Such
  an ore now counts as not provably hidden and the chunk is left alone.

Nothing else changed from 2.2.3; config and data stay the same.

Tests: 38 unit tests.

The attached JAR is signed with the Sentinel suite certificate (`CN=Sentinel Suite`, SHA-256 `64:10:FE:2E:43:F2:23:F6:BD:55:94:BA:20:26:F2:54:0B:36:D7:26:F1:2D:69:4E:4C:B5:BF:22:03:C3:82:91`, self-signed). Checksums are in `SHA256SUMS.txt`.
