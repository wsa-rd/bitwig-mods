## Bitwig - Mods

Devices and mods for Bitwig Studio, loaded through [Patchbay](https://github.com/shaboogen-dev/Patchbay).
Each product has its own folder with everything in it: the files to install, a guide and the source.

## Devices

| Device | Type | What it does |
| --- | --- | --- |
| [Shape](shape/Shape.bwmodulator) | Modulator | Curve envelope on Bitwig's own curve editor with a Trigger selector (notes from any track, LFO, Trigger, Scan) and four mod knobs with different modes (example. Morph, Fold, Invert, Steps) to manipulate the shape of the curve. Needs the mod "Devices: Shape". [Guide](shape/README.md) |

## Mods

| Mod | Version | Download |
| --- | --- | --- |
| Devices: Shape (companion of the Shape device) | 0.1.0 | [`shape-0.1.0.zip`](https://github.com/wsa-rd/bitwig-mods/releases/download/shape-v0.1.0/shape-0.1.0.zip) |

## Install

**Patchbay Launcher:**
Adding Sources: On both sections "Sources > Mods" and "Sources -> Devices" add `wsa-rd/bitwig-mods`
That all functionalities work, Shape needs to be activated in both sections "Mods->Devices" and "Devices->Modulator" in Patchbay Launcher.


## Compatibility

Tested with Bitwig Studio 6.1.7 on Windows (x64) and Bitwig Studio 6.1.10 on Linux with Patchbay 0.36.0-dev.17. Other Bitwig versions may work
(Patchbay translates mods between Bitwig builds) but are not tested yet.

## License

[MIT](LICENSE) © 2026 wsa-rd

Independent project, not affiliated with or endorsed by Bitwig GmbH. Bitwig and Bitwig Studio are trademarks of
Bitwig GmbH. The files here contain only this project's own code and data; Bitwig's own parts (example curve editor,
icons, note chooser) come from your Bitwig installation.
