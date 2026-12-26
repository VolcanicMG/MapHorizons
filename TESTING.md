# Testing

`tools/test/run-suite.sh` runs MapHorizons' standard checks end to end on a headless (Xvfb) dev client, for NeoForge
and Fabric, and writes a results folder with a pass/fail `summary.md`. Run it after every major change and when
porting to a new Minecraft version.

## Quick start

```sh
# Whole suite, both loaders, against the 1.3.0 jars as the A/B baseline:
tools/test/run-suite.sh --mc 1.21.1 --loader both \
    --baseline "$HOME/mcdev/baselines/maphorizons/1.3.0/maphorizons-{loader}-1.3.0.jar"

# One loader, some cases, a jar you built elsewhere:
tools/test/run-suite.sh --loader fabric --cases repro,smoke --jar /path/to/maphorizons-fabric-1.3.1.jar
```

| Option | Default | Meaning |
|---|---|---|
| `--mc` | `1.21.1` | Picks `tools/test/versions/<mc>.properties` and `~/mcdev/deps/<mc>/<loader>/` |
| `--loader` | `both` | `neoforge`, `fabric` or `both` |
| `--jar` | this checkout's built jar (`maphorizons-<loader>-<mod_version>.jar` or `maphorizons-<loader>-<mc>-<mod_version>.jar`) | Jar under test; `{loader}` is replaced |
| `--baseline` | none | Jar to compare against, usually the last release; `{loader}` is replaced |
| `--cases` | `build,selfcheck,ab,repro,smoke`; without `--baseline`, `ab` is left out and `summary.md` says so | Comma-separated subset. Unknown names are rejected. Asking for `ab` explicitly without `--baseline` is a FAIL |
| `--expect-baseline-crash` | `auto` | `yes`: the baseline must crash in `repro`. `auto`: yes when the baseline jar has no 1.3.1 guard (checked in its `LeafTextureMixin`). `no`: just report it |
| `--out` | `~/mcdev/results/maphorizons/<mc>-<timestamp>/` | Results folder |
| `--deps` | `~/mcdev/deps/<mc>` | Folder with `<loader>/` runtime mods, to run the same jar against another Distant Horizons version (the `build` case still compiles against the default) |
| `--fresh-world` | off | Rebuild the cached test world |

Tolerances (environment variables): `PIX_TOLERANCE` (default 0.1, % of pixels allowed to differ by more than 8/255),
`MEAN_LIMIT` (default 0.5, mean per-channel difference out of 255; catches a uniform tint), `MINIMAP_CROP`,
`NOISE` (regex of environment-only log lines the log comparison ignores).

Results: `summary.md` plus per loader `build.log`, `selfcheck.log`, `ab/{baseline,candidate}/` (screenshots and
`latest.log`), `ab/diff/` (baseline | candidate | differing pixels in red), `ab/pixels.txt`, `ab/logcompare.txt`,
`repro/{baseline,candidate}/`, `repro/diff/` (before | after), `repro/pixels.txt`, `smoke/`. The exit code is 0 only if
nothing failed. Rows are PASS, FAIL or INFO (reported, not judged).

Ctrl-C, `kill` (TERM) or a timeout stops the running client too (a suite started with `&` from a script ignores
SIGINT, as POSIX shells do; use TERM), found by process tree: the run's own session (xvfb-run,
Xvfb, Gradle wrapper), the single-use Gradle daemon that wrapper forked, and the Minecraft JVM in that daemon's
session. Other Gradle daemons, and anything merely watching the game folder (`tail -f`, a viewer), are left alone. The clients are silent (no audio server, master volume 0) and never
download a JDK (`org.gradle.java.installations.auto-download=false`).

Nothing the suite produces can be committed: `--out` inside the git work tree is refused, and `tools/test/.gitignore`
covers build output, worlds, screenshots, logs and jars.

Needs: the versions file's `java_home`, else JDK `~/.local/jdks/jdk-<java>*` (else `JAVA_HOME`), `xvfb-run`,
`python3`, and the dependency jars the `build` case compiles against (see README). No other tools; the pixel diff is `tools/test/ImgDiff.java`.

## Test cases

Every case that runs the game also fails on a crash, a missing `TESTDRIVER quit`, or any `TESTDRIVER error` /
`TESTDRIVER unknown command` line.

| Case | What it proves | Pass criteria |
|---|---|---|
| `build` | Both loader jars build from this checkout, and the test driver never ships | `./gradlew :<loader>:build` succeeds, the jar exists, and `jar tf` lists it with no `testdriver` classes |
| `selfcheck` | Bitsets, terrain maths and the Fabric config parser still behave | `:common:selfCheck` prints `MapHorizons self-check passed` |
| `ab` (pixels) | Terrain on Xaero's maps looks exactly as with the baseline jar | Same world, positions and configs, no repro trigger, animals cleared before shooting. Overworld and Nether (Xaero cave mode) World Map at zoom 0.5, 2 and 8, plus the Minimap (cropped to inside its frame), 8 shots. Each is within `PIX_TOLERANCE` and `MEAN_LIMIT`. The Nether minimap is compared like the rest when both runs' Minimap shows the same cave layer (the driver logs `minimapCaving` with every shot). Xaero's Minimap auto cave mode probes the blocks above the player and sometimes settles on the surface (the Nether roof, nearly black) in one run and a cave layer in another. If both runs logged a numeric layer and they differ, both jars retake that shot once (`scripts/ne_minimap.txt`); only if the layers still differ is it reported as info only, with both layers. A missing or non-numeric layer is compared strictly |
| `ab` (logs) | Nothing new goes wrong behind the pictures | MapHorizons' attach / index built / detach lines are identical, and the candidate has no WARN/ERROR line the baseline lacks (timestamps and numbers normalised; `NOISE` lines ignored; driver errors are not hidden). Counters (region queries, chunk colour calls, regions computed) are listed side by side: query counts depend on frame timing, regions computed should match |
| `repro` | Issue #1 (`"this.colorBuffer" is null` in `LeafRegionTexture.uploadNonCache`) cannot crash the game, and the trigger still reaches the bug | With the World Map open, the driver puts painted tiles into the state Xaero's world-save refresh leaves them in (heights reset, colour buffer dropped, still queued for upload) and lets Xaero's own upload run, in two phases: 2 highlight-only tiles, then 2 explored tiles under the player. Candidate: ≥1 tile armed in each phase, every armed tile uploaded in both phases, no crash, and the highlight-only phase leaves the picture within the pixel tolerances. Baseline: when a crash is expected (`--expect-baseline-crash`), it must crash with the NPE, else `repro-baseline` FAILs. `repro/diff/`: before/after for both phases; the explored tiles turning into DH paint is expected (their Xaero data was dropped) |
| `smoke` | Normal play still works | Overworld walk and Nether up/down moves across cave layers with the Minimap on and the World Map opened. No MapHorizons/Xaero ERROR line, no `WARN ... MapHorizons:` line (its degrade paths), and a parsed `regions computed` number greater than 0 |

The test world (seed 12345, peaceful, render distance 2) is built per MC version and loader on the first run, or with
`--fresh-world`: one launch creates it (`create`, then `waitworld` until Xaero's map session is up), the config edits
are checked, and a second launch lets Distant Horizons generate a 32-chunk radius in both dimensions. It is cached in
`~/mcdev/cache/maphorizons-test/<mc>-<loader>/` (with DH generation then capped at 1 chunk, so every later run starts
from identical data) only if both launches reached `TESTDRIVER quit` without a crash; the copy is written to a temp
folder (`mktemp`) and moved into place, and marked with `.complete`. A cache without `.complete` is rebuilt. Builds
for the same MC version and loader take a lock (`flock` on `<cache>/<mc>-<loader>.lock`), so parallel suites wait for
each other instead of colliding.

## How it works

- `tools/test/runner/` is a separate Gradle build with a test-only mod (`mhtestdriver`) that runs
  `<gameDir>/devscript.txt`, one command per client tick (`create`, `open`, `waitworld`, `wait`, `cmd`, `map <zoom>`,
  `close`, `shot`, `stats`, `arm [highlight|explored|all]`, `quit`; see `TestDriver.java`). `create` and `open` wait
  for the title screen and leave any other pre-world screen after 10 s (Distant Horizons' update notice, for one). It reaches MapHorizons only by reflection, so any MapHorizons jar can
  be tested, and it never ends up in the MapHorizons jar.
- The jar under test and the deps (`deps` globs in the versions file, exactly one jar each) are copied into
  `<gameDir>/mods/`. NeoForge
  loads them as they are; Fabric Loader remaps the production jars, nested jars included, at startup.
- `tools/test/scripts/*.txt` are the driver scripts per case. To change positions or zooms, edit them; the A/B
  baseline and candidate always run the same script.

Typical run time on this machine (WSL2, llvmpipe): about 15 minutes per loader with a cached world, plus about 10
minutes per loader to build the world.

## Adding a Minecraft version or loader

1. Fetch the runtime mods (Distant Horizons, Xaero's World Map, Xaero's Minimap) from Modrinth:
   `tools/test/fetch-deps.py <mc> <loader>`. It picks the newest release for that version and loader (pin one with
   `project=<version_number>`), checks each file's sha512 against the Modrinth API before saving it to
   `~/mcdev/deps/<mc>/<loader>/` (removing older jars of the same project), and records it in
   `~/mcdev/deps/<mc>/SOURCES.md`. Test jars never go in the repo.
2. Copy `tools/test/versions/1.21.1.properties` (obfuscated, Java 21) or `26.3.properties` (unobfuscated, Java 25)
   to `<mc>.properties` and set Java, the ModDevGradle and Loom plugin versions, NeoForge, Fabric Loader and Fabric
   API. Optional keys:

   | Key | Effect |
   |---|---|
   | `java_home` | JDK for the runner and the client (`~` allowed), instead of `~/.local/jdks/jdk-<java>*` |
   | `obfuscated=false` | Fabric runner from `runner/fabric-unobf/` (Loom's no-remap `net.fabricmc.fabric-loom`, no mappings) |
   | `compat` | Driver code for that Minecraft API: `runner/common/src/<compat>/java` (default `mc1211`; `mc26` for 26.x) |
   | `client_jvm_args` | Extra client JVM arguments, e.g. `-Drenderpearl.vulkan.allowcpudevice=true`: 26.4 skips CPU Vulkan devices (Xvfb's llvmpipe), and Xvfb has no GLX for OpenGL |
   | `neo_early_window=false` | Writes `earlyWindowControl = false` to the NeoForge game dir's `config/fml.toml` (NeoForge 26.x's early window can't start under Xvfb) |

3. If the new version changed the Minecraft or Xaero APIs the driver uses, add a `Compat` class for it
   (`runner/common/src/<compat>/java`: screens, world creation, `Screenshot.grab`, the dimension id, Xaero's texture
   handle and colour format) and point `compat` at it. `TestDriver` itself calls only APIs every version shares.
4. Run the suite with `--fresh-world` and a baseline jar from the previous release. Check the screenshots by eye once;
   after that the pixel diffs do the comparing.
