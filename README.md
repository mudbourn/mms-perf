# mms-perf

Performance mod for the MMSLive01 pack on Minecraft 26.3 (Fabric, Java 25).

## Features

Server and common:

- Fair per-player chunk scheduling with look-ahead prefetch. Off by default; enable `scheduling.enabled` in `config/mms_worldgen.json`. `/mmswg sched` shows the state.
- Movement guard that rejects moves into unready chunks, teleport preloading, and prechunking around players.
- Chunk stall diagnostics that log main thread waits for a chunk.
- Optional structure template disk cache (`templates.disk_cache`).
- Parity harness that records and checks chunk hashes (`parity.mode`, `/mmswg parity`).
- Lock-free TerraBlender `Area.get`, only with TerraBlender present.
- Biomes We've Gone biome lookup cache and terrain extension skip (`compat.bwg_biome_cache`), only with BWG present.
- Rust density sidecar (`rust.noise_mode`: `off`, `shadow`, `on`; off by default). It evaluates a dimension's final density in native code with bit-identical results, falling back to vanilla for chunks with blending or structures. `/mmswg rust` shows the state and `/mmswg router dump` lists what could be translated.

Client:

- Bobby: keeps the untainted light layers of fake chunks compressed in native memory (heap fallback when the library is missing), frees the light layers of a saved fake chunk and keeps the tainted-light shift in one place. Only with Bobby present.
- Xaero's Minimap and World Map: halves the per-frame chunk write budget. Only with each mod present.
- World leak fixes: clears references that other mods keep to a client world after leaving it.
- Soft model bake cache so the GC can reclaim shared bake results.

Patches for other mods use one mixin config per target with a load gate, so removing a mod from the pack disables its patch.

## Build

```bash
./gradlew build
```

Needs Java 25, `python3` and a Rust toolchain. Targets without their Rust std or `cargo-zigbuild` are skipped; pass `-Pnatives.require=true` to fail instead. Third-party jars go in `libs/26.3/` (see `WORKSPACE.md`).

## Credits

The Bobby, Xaero write budget, world leak and model cache work originated in mms-ferrite, the MMS backport of Ferrite by VoiceLessQ (MIT). The scheduling and worldgen work comes from mms-worldgen.

## License

GPL-3.0-only. Files derived from mms-ferrite keep their MIT notice; see `LICENSE`.
