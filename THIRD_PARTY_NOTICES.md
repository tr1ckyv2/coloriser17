# Third-party notices

Coloriser 17 is licensed under AGPL-3.0 (see `LICENSE`). The following projects and components
were used as build dependencies, references, or sources of ColorOS 17 hook knowledge. Their own
licenses and copyrights remain in effect.

## Bundled for compilation only

### libxposed API 101.0.0

- File: `app/libs/api-101.0.0.jar`
- License: Apache License 2.0 — full text in `licenses/Apache-2.0.txt`
- Source: https://github.com/libxposed/api
- The jar is a `compileOnly` dependency and is not packaged into the APK. LSPosed provides the API implementation at runtime.

## Reference and inspiration projects

These projects were consulted to learn how ColorOS 16/17 SystemUI is structured and how other
community modules hook it. No third-party project is bundled as an app or asset. The hook targets
and a small number of short, adapted interaction patterns (for example the tile-state check and
clear-all button layout handling) come from these GPL-compatible sources; the GPL-3.0 projects
below may be combined with this AGPL-3.0 work under the GPL-3.0 section 13 compatibility terms.

| Project | License | Consulted for |
| --- | --- | --- |
| [rikumi/coloros-mod](https://github.com/rikumi/coloros-mod) | GPL-3.0 | ColorOS 17 QR tile/slider corner hooks, active tile color drawables, panel blur/mix config, clear-all button, gesture handle width. |
| [SANWU5/c17-statusbar](https://github.com/SANWU5/c17-statusbar) | GPL-3.0 | ColorOS 17 status bar and horizontal battery drawable classes, iOS-style icon research. |
| [suqi8/OShin](https://github.com/suqi8/OShin) | AGPL-3.0 | Feature organisation and ColorOS customization ideas. |
| [MiToverG422/ONextBox](https://github.com/MiToverG422/ONextBox) | GPL-3.0 | ColorOS 17 libxposed module architecture. |
| [DHD2280/Oxygen-Customizer](https://github.com/DHD2280/Oxygen-Customizer) | GPL-3.0 | OxygenOS/ColorOS customization concepts. |
| [MuYuanXing/FrostShade](https://github.com/MuYuanXing/FrostShade) | MPL-2.0 | Frosted-glass UI concepts. |
| [Luckyumimi/Color-lyric](https://github.com/Luckyumimi/Color-lyric) | See repository | libxposed API 102 module structure. |
| [luckyzyx/LuckyTool](https://github.com/luckyzyx/LuckyTool) | GPL-3.0 | ColorOS modification reference. |
| [Zechariah0825/LuckyTool-Reborn](https://github.com/Zechariah0825/LuckyTool-Reborn) | GPL-3.0 | ColorOS 17 compatibility notes. |
| [thesajidalam/coloroslab](https://github.com/thesajidalam/coloroslab) | MIT | ColorOS feature catalog reference. |
