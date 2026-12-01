SentinelAX-ray 2.2.3: ore hidden again is shown again.

- **An ore hidden again stayed stone for good.** A revealed ore that had been out of sight for 10 s (and more than 16
  blocks away) is sent as its stand-in rock again. The line-of-sight filter read that stand-in as "the ore is gone" and
  forgot it, so the ore was never shown again, even in plain sight, until the chunk was resent. The filter now knows
  its own stand-ins.
- **Faster and fair line-of-sight checks.** An ore with every face against an opaque block is *sealed* and set aside
  until a block next to it changes (a dig, an explosion: every change reaches the player and unseals it), so the scan
  only walks the ores that can be seen at all; it starts with the chunks nearest to the player, resumes where the last
  one ran out of budget, and players take turns; rays start at the ore and walk to the eyes, so a buried ore stops at
  once. Most hidden ores are buried, so the budget now goes to the ones in caves and ravines.
- **Placing an ore block** (silk touch) marks it as seen by the player who placed it.

Tests: 38 unit tests. Live: `axray_probe` 12/12 (new: back in the cave, the ore hidden again is revealed again; 2.2.2
fails it), `refresh_probe --mode ore` 15/15, `mining_probe` (legit miner not flagged, x-ray miners and TNT at hidden ore
flagged), on Paper 26.2, 26.3 and 1.21.11, together with the other Sentinel plugins.

The attached JAR is signed with the Sentinel suite certificate (`CN=Sentinel Suite`, SHA-256 `64:10:FE:2E:43:F2:23:F6:BD:55:94:BA:20:26:F2:54:0B:36:D7:26:F1:2D:69:4E:4C:B5:BF:22:03:C3:82:91`, self-signed). Checksums are in `SHA256SUMS.txt`.
