SentinelAX-ray 2.3.1: code clean-up, no change in behaviour.

- The chunk-packet rewriting, ray casting, config update and server-reflection code that SentinelAX-ray and SentinelAE both had a copy of now lives in one place, the new [SentinelCommon](https://github.com/dilmuratovv/SentinelCommon) repository (a git submodule, compiled into each jar; the plugins stay separate jars and need nothing else installed). Plugin code 2446 -> 1806 lines.
- Configs, commands, permissions and stored data are unchanged.
