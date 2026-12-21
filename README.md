# bitwig-mods

Devices and mods for Bitwig Studio, loaded through [Patchbay](https://github.com/shaboogen-dev/Patchbay).
Each product has its own folder with everything in it: the files to install, a guide and the source.

## Devices

| Device | Type | What it does |
| --- | --- | --- |
| [Shape](shape/Shape.bwmodulator) | Modulator | Curve envelope on Bitwig's own curve editor with a Trigger selector (notes from any track, LFO, Trigger, Scan) and four mod knobs: Morph, Fold, Invert, Steps, Delay, Early, Late, Reverse, Phase, Smooth. Needs the mod "Devices: Shape". [Guide](shape/README.md) |

## Mods

| Mod | Version | Download |
| --- | --- | --- |
| Devices: Shape (companion of the Shape device) | 0.1.0 | [`shape-0.1.0.zip`](https://github.com/wsa-rd/bitwig-mods/releases/download/shape-v0.1.0/shape-0.1.0.zip) |

## Install

**Patchbay Launcher:** Sources > Mods > + Add, type `wsa-rd/bitwig-mods` and click Check. The mods show in the
Mods tab, the devices in the Devices tab. Install both parts of a device that needs a mod, then restart Bitwig.

**By hand (Patchbay):**

1. Mod: download the ZIP from the table above and add it in Patchbay with **Add Mod...**.
2. Device: download the device file into a folder of your own, then in Patchbay select **Framework: Nitro
   Devices**, click **Device folders...** and add that folder.
3. Restart Bitwig.

## Compatibility

Tested with Bitwig Studio 6.1.7 on Windows (x64) with Patchbay 0.36.0-dev.17. Other Bitwig versions may work
(Patchbay translates mods between Bitwig builds) but are not tested yet.

## License

[MIT](LICENSE) © 2026 wsa-rd. Each product folder holds its source; how to build it is in its `BUILDING.md`.

Independent project, not affiliated with or endorsed by Bitwig GmbH. Bitwig and Bitwig Studio are trademarks of
Bitwig GmbH. The files here contain only this project's own code and data; Bitwig's own parts (curve editor,
icons, note chooser) come from your Bitwig installation.
