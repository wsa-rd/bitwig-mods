## Bitwig - Mods

Devices and mods for Bitwig Studio, loaded through [Patchbay](https://github.com/shaboogen-dev/Patchbay) and
[Patchbay-launcher](https://github.com/arius77R/patchbay-launcher).

<!-- Patchbay Launcher reads the device info (Devices > Modulator) from this table. Keep one row per device.
| Device | Type | What it does |
| --- | --- | --- |
| [Shape](shape/Shape.bwmodulator) | Modulator | Draw a curve and use it as a modulator. Start it from notes on any track, run it as an LFO, fire it with a button or scan through it. Four mod knobs reshape it while it plays: morph points to new places, fold, invert, step, delay, skew, reverse or smooth it. Needs the mod "Devices: Shape". |
-->

## [Shape](shape/README.md)

A curve modulator built on Bitwig's own curve editor. Start the curve from notes on any track, an LFO, a trigger
button, or scan through it by hand. Four mod knobs change the curve while it plays, with modes such as Morph, Fold,
Invert and Steps.

<img src="shape/shape.gif" width="320" alt="Turning a Shape mod knob moves a point of the curve">

### Install

Shape has two parts, a device and a mod, and needs both to work fully. In Patchbay Launcher:

1. Add `wsa-rd/bitwig-mods` under **Sources > Mods** and again under **Sources > Devices**.
2. Activate Shape under **Mods > Devices** and again under **Devices > Modulator**.

Direct downloads: [device (`Shape.bwmodulator`)](shape/Shape.bwmodulator) ·
[mod (`shape-0.1.1.zip`)](https://github.com/wsa-rd/bitwig-mods/releases/download/shape-v0.1.1/shape-0.1.1.zip)

### Compatibility

Tested with Patchbay 0.36.0-dev.17 on:

- Bitwig Studio 6.1.7, Windows (x64)
- Bitwig Studio 6.1.10, Linux

Other Bitwig versions may work (Patchbay translates mods between Bitwig builds) but are not tested yet.

---

## License

[MIT](LICENSE) © 2026 wsa-rd

Independent project, not affiliated with or endorsed by Bitwig GmbH. Bitwig and Bitwig Studio are trademarks of
Bitwig GmbH. The files here contain only this project's own code and data; Bitwig's own parts (example curve editor,
icons, note chooser) come from your Bitwig installation.
