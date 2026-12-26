# Changelog

## 1.3.2

- Distant Horizons 3.5: now runs with it. 1.3.1 refused to load with DH 3.5 (its version limit was below 3.5); the same jar works
  with DH 3.4 and 3.5, and painting is unchanged. DH's new rendering format doesn't affect the map, which reads DH's
  stored terrain.
- No upper Distant Horizons version limit any more, so a new DH release doesn't stop the game from starting. If a
  future DH is incompatible, terrain painting turns itself off and says so in the log.
- Minecraft 26.4.1: the 26.4 jars now load on it too. On NeoForge, use 26.4.1.3-beta or older for now: Xaero's mods
  (World Map 1.47.7, Minimap 26.6.6) crash on 26.4.1.4-beta and newer when a player joins, with or without MapHorizons.

## 1.3.1 for Minecraft 26.4

- Minecraft 26.4 builds for NeoForge (26.4.0.33-beta+; NeoForge has no stable 26.4 release yet) and Fabric (Fabric API
  0.169.4+26.4), built against Distant Horizons 3.4.1-26.4, Xaero's World Map 1.47.5 (Fabric) / 1.47.6 (NeoForge)
  and Xaero's Minimap 26.6.4 / 26.6.5. Jars: `maphorizons-neoforge-26.4-1.3.1.jar`, `maphorizons-fabric-26.4-1.3.1.jar`.
- Includes the 1.3.1 fix for the Xaero's World Map crash (`"this.colorBuffer" is null` in
  `LeafRegionTexture.uploadNonCache`, issue #1); Xaero 1.47.5 and 1.47.6 still have the same unguarded call.
- Same features, config keys and data files as the 26.3 build (FTB Teams still compiled out). Every Xaero and DH
  hook is unchanged against these versions.

## 1.3.1 for Minecraft 26.3

- Minecraft 26.3 builds for NeoForge (26.3.0.119+) and Fabric (Loader 0.19.5+, Fabric API), built against Distant
  Horizons 3.4.1-26.3, Xaero's World Map 1.47.3 and Xaero's Minimap 26.6.3. Needs Java 25. Jars now carry the
  Minecraft version: `maphorizons-neoforge-26.3-1.3.1.jar`, `maphorizons-fabric-26.3-1.3.1.jar`.
- Includes the 1.3.1 fix for the Xaero's World Map crash (`"this.colorBuffer" is null` in
  `LeafRegionTexture.uploadNonCache`, issue #1); Xaero 1.47.3 still has the same unguarded call.
- Same features and config keys as 1.3.1 on 1.21.1, except FTB Teams: it has no 26.x release yet, so these builds
  ship without team scoping (open and full-atlas modes work; with FTB Teams installed anyway, the mod logs a warning
  and shares exploration openly). `teamScoped` has no effect until a build with FTB Teams support.
- Exploration data moves to `data/maphorizons/explored.dat`; a 1.21.1 world's `data/maphorizons_explored.dat` is
  moved there on first start, so upgraded worlds keep their exploration. NeoForge keeps the server config file name
  `maphorizons-server.toml`, but NeoForge 26.x reads per-world overrides from `<world>/syncedconfig/` instead of
  `<world>/serverconfig/`: move an existing override there (the mod logs a warning while the old one is present).
- Map colours follow 26.3's tint sources the way Xaero does (water and other fluids tint through their fluid model).

## 1.3.1

- Fixed a crash in Xaero's World Map (`NullPointerException ... "this.colorBuffer" is null` in
  `LeafRegionTexture.uploadNonCache`), seen in the Nether in singleplayer (issue #1). Xaero can drop a map tile's
  colour buffer while the tile is still waiting to be uploaded; with MapHorizons painting that tile, the upload then
  failed and took the game down. MapHorizons now lets that upload finish without the missing buffer. The underlying
  Xaero bug is still there; this only stops it crashing. No config or behaviour changes.
- Jar names now include the Minecraft version: `maphorizons-neoforge-1.21.1-1.3.1.jar` and
  `maphorizons-fabric-1.21.1-1.3.1.jar`. Remove the old jar when updating, or the mod id loads twice.

## 1.3.0

- Distant Horizons 3.4: built against DH 3.4.0 and now requires DH 3.4.x (NeoForge `[3.4,3.5)`, Fabric breaks
  `<3.4` / `>=3.5`). 1.2.0 refused DH 3.4. Nothing else changed: every DH internal the mod reads is the same in 3.4.0
  (compiled and self-checked against it), and the shared terrain format is unchanged. DH 3.4 upgrades its world
  databases on first load; server and clients should run the same DH version for terrain sharing.
- Faster map updates while Distant Horizons generates: a region only re-reads the DH sections that changed instead
  of all of them, and the painting worker reuses its buffers instead of allocating ~6 MB per repaint. A DH update
  that landed while its region was being painted is no longer dropped. Same pixels as before.

## 1.2.0

- Fabric 1.21.1 build (`maphorizons-fabric-1.2.0.jar`, needs Fabric API) alongside NeoForge
  (`maphorizons-neoforge-1.2.0.jar`). Same features, FTB Teams scoping included. Fabric config files use the same keys
  in `config/`; the server file is read at server start (no hot reload), client options have a simple settings screen
  behind the MapHorizons… button in Xaero's settings.
- NeoForge behaviour and config keys unchanged. The jar is renamed `maphorizons-1.1.0.jar` →
  `maphorizons-neoforge-1.2.0.jar`: remove the old jar when updating, or the mod id loads twice.

## 1.1.0 — 2026-10-23

- Terrain sharing: in multiplayer the client fetches Distant Horizons sections it may see but has not loaded itself
  (beyond its own DH range) from the server's DH database, nearest first, and stores them through DH's own update
  path, so they show on Xaero's maps and in DH's 3D view and persist in the client's DH store. Team mode limits it to
  the team's (and allies') exploration; otherwise everyone's exploration is fetchable by everyone.
- Server config: `shareTerrain` (true), `shareKBps` (512 per player), `shareGlobalKBps` (4096). Client config:
  `fetchMaxDistance` (16384 blocks). Needs Distant Horizons with the same network protocol on both sides; never used
  in singleplayer.
- The explored sync always carries "explored by anyone" and the server's sharing protocol.
- Painting reads DH sections straight from the DH database, so far sections no longer trigger DH sync requests.
- Review fixes: the "explored by anyone" set is only sent when the client paints unexplored land (no leak of other
  teams' trails in team mode); oversized sections are reported missing instead of disconnecting the client; each
  section is fetched at most once per session; the fetch queue is distance-filtered, capped at 4096 and sorted only
  when it changes; region repaints while sections stream in are debounced to one per 1.5 s; rate limits follow
  config reloads.
- Sharing works per 64x64 section, so team mode can reveal up to ~48 blocks past the explored edge.

## 1.0.0 — 2026-10-23

First release of MapHorizons.

- Distant Horizons terrain painted into undiscovered chunks of Xaero's World Map (and the minimap in world-map
  mode), with water and lava depth darkening and height shading. Real Xaero terrain always wins.
- Server-tracked exploration per player (chunks actually sent to them), synced every `syncIntervalSeconds`.
- Modes: full atlas (default: paint everything your Distant Horizons has), open, and team (opt-in via `teamScoped`,
  FTB Teams, allies included via `shareWithAllies`).
- Nether support: paints the floor under the bedrock roof on Xaero's cave layers.
- Optional network channel; dedicated servers never load Xaero, DH or client classes.
- Empty regions are remembered, so Xaero does not keep re-requesting them; DH streaming only recomputes regions
  already on screen.
- A dimension change mid-read no longer turns painting off; only a DH API mismatch does.
- DH heights are read relative to the dimension's minimum Y (fixes the Nether roof check in dimensions with minY != 0).
- `cacheRegions` is capped at 256.
- Colours now come from Distant Horizons (texture average + biome tint, like the DH view) instead of flat vanilla
  map colours: the client level is used for colour lookups, and in singleplayer the matching DH level supplies
  the data. A failing colour lookup is logged once.
- Stronger per-pixel slope shading (default `shadeStrength` 1.0), closer to Xaero's look.
- Regions with missing DH sections are retried every 30 s; new `debugLogging` option to diagnose holes.
- New `colorMode` (default `XAERO`): Xaero's top-face texture colours with biome tints and see-through water, so
  painted terrain matches explored terrain; `DH` keeps Distant Horizons' colours. Falls back to DH colours if
  Xaero's colour code fails.
- Water now darkens the floor by depth like Xaero (one light level per block), so rivers and shallow seas read as
  water instead of land under a tinted sheet.
- Terrain from Distant Horizons' rough first pass (columns below the FEATURES generation step, stored as blocky
  2x2..16x16 squares) is shaded from a smoothed height field, so it no longer shows a grid of lines; fully generated
  terrain is shaded exactly as before.
- Slope shading continues across 512-block region borders (no more straight lines at region edges).
- Xaero colours no longer switch off for the whole session after one failing block or a lookup after disconnect;
  the colour cache is cleared on logout and resource reload; a colour-mode switch mid-compute can't store old
  colours; a new server never inherits the previous connection's explored state.
- In-game settings: Mods > MapHorizons > Config, plus a "MapHorizons…" button on Xaero's World Map settings screen.
- Attaching to Distant Horizons is polled each tick from the current client level instead of relying on DH's
  level-load events, so singleplayer and multiplayer attach reliably; attach, detach and attach failures are
  always logged.
