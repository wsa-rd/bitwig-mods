# Building Shape

Only needed to change Shape. To use it, install the released files ([README](README.md)).

## What you need

| What | Notes |
| --- | --- |
| Windows x64 | the build targets `windows-x86_64` |
| Bitwig Studio **6.1.7** | its `bitwig.jar` / `libs.jar` compile the Nitro code and the mod. Nothing from Bitwig is in this repository. |
| [polarity/bitwig-devices-blueprint](https://github.com/polarity/bitwig-devices-blueprint) | Nitro compiler bridge and document tools, set up as its `docs/BUILD.md` says (Python `.venv`, host tools for Bitwig 6.1.7). Used at build time only, never copied here (its codec and compiler bridge are GPL-3.0-only, `nitro_ast` is MIT). |
| JDK 21 or newer | compiles the mod |
| Patchbay (BML) | its `modkit/` builds the mod, its loader runs the offline check |

Paths outside this repository come from environment variables:

| Variable | Default |
| --- | --- |
| `SHAPE_BLUEPRINT` | `vendor\bitwig-devices-blueprint` next to this repository |
| `SHAPE_BITWIG` | `C:\Program Files\Bitwig Studio` |
| `SHAPE_JDK` | `C:\Program Files\Zulu\zulu-25\bin` |
| `SHAPE_BML` | `%LOCALAPPDATA%\PatchbayLauncher\installs\BML-0.36.0-dev.17-windows` |

## Files

| File | What |
| --- | --- |
| `Shape.bwmodulator` | the built device (written by `device/build.py`) |
| `mod.json` | the mod's manifest. The folder name is the mod id: Patchbay Launcher reads `shape/mod.json`. |
| `device/` | `build.py` writes the device; `bitwig-project.json` is the blueprint project file (keep its UUID: saved projects find Shape by it); the Nitro engines `shape_*.nitro`; helpers `docparts.py`, `ratesteps.py`, `paths.py`; `nitro_ast.py` for the blueprint's preflight |
| `mod/` | `build.py` builds the mod; `build.json`; `src/` the Java source (kept flat, the build puts it into its package folders) |
| `build/` | local output, not committed |

## Commands

From this folder, with the blueprint's Python (`<blueprint>\.venv\Scripts\python.exe`):

| Task | Command |
| --- | --- |
| Build the device | `python device\build.py` |
| Build the mod into `build\mod\shape` and run BML's offline check (prints `PREPARE_OK`) | `python mod\build.py --check` |
| The same, then install the mod into your Patchbay (Bitwig closed) | `python mod\build.py --install` |

Tests and further offline checks are kept in the maintainer's workspace. Some code comments name the maintainer's
notes (`research/...`), which are not part of this repository.
