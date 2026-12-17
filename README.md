# Barberfish+

A personal fork of [Barberfish](https://github.com/jpweytjens/Barberfish) 5.0 with its own package
(`io.github.aryeh95.barberfish`), update channel and additions:

- Eight [Double fields](docs/double-fields.md): two HUD slots in one cell, side by side or stacked.
  A half whose sensor is missing, or that needs a route when none is loaded, drops out and the
  other value fills the cell.
- **Climb-triggered slot auto-swap**: any HUD or Double slot can swap to a secondary field (such as
  Grade, VAM, W/kg, or Ascent Remaining) automatically when entering a route climb or a >= 4%
  gradient, with hysteresis so rolling road never flickers.
- **Custom HUD & Profile tap-cycle distance scales**: choose the lookahead distances cycled when
  tapping the elevation profile during a ride, as whole numbers in your unit (e.g. `1, 3, 5, 10` mi
  or `1, 2, 5, 8` km), per profile's HUD.
- **W/kg**, **VAM**, **Gears**, and **Combined Front & Rear Tires** as standalone fields, HUD
  slots, and Double halves.
- Elevation, Ascent and Descent as HUD and Double slots, so the colored grade and the current
  elevation can share a cell.
- Avg, Lap Avg, Last Lap Avg and Max Cadence, as fields and slots, with cadence threshold coloring.
- Ride Remaining can add the descent left as a third value, lay its values side by side, and hide
  its header.
- Distance, Ascent and Descent read 0 before the ride and hold their total while paused.
- Front, Rear, and combined Front & Rear tire pressure fields/slots for Outrider TL sensors,
  colored per tire by how far the pressure is from a target, plus a background **Tire Alert
  Overlay** that pops up over ride and map pages on rapid pressure drops or red-band pressure loss
  during a ride.
- A shift overlay after [Ki2](https://github.com/valterc/ki2)'s: when you shift onto the smallest
  or largest cog, into a cross-chained combination, or on every shift, the gears show over the ride
  screen for a moment, with drivetrain low-battery badges and one-time low-battery warnings.
- **Settings backup & restore**: export or import all Barberfish+ configurations as a portable JSON
  file.
- The Wind field, HUD slot and map windsock from the developer's unreleased wind work, with
  **Show speed** and a Headwind-style layout on the Wind slot (needs the Headwind extension).

[docs/custom-build.md](docs/custom-build.md) has the details and the [changelog](CHANGELOG.md) the
history. Everything else below is upstream's; its guides live on [barber.fish](https://barber.fish).

[![Release](https://img.shields.io/github/v/release/Aryeh95/barberfish)](https://github.com/Aryeh95/barberfish/releases/latest)
[![Download](https://img.shields.io/badge/download-barberfish.apk-2ea44f?logo=android&logoColor=white)](https://github.com/Aryeh95/barberfish/releases/latest/download/barberfish.apk)
[![Downloads](https://img.shields.io/github/downloads/Aryeh95/barberfish/barberfish.apk)](https://github.com/Aryeh95/barberfish/releases)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)
<div align="center">

<picture><source media="(prefers-color-scheme: dark)" srcset="docs/logo_night.png"><img src="app/src/stable/res/drawable/ic_extension.png" width="100" alt="Barberfish"></picture>

### Barberfish

*[Barberfishes](https://en.wikipedia.org/wiki/Johnrandallia) keep Hammerheads sharp, in [the ocean](https://www.instagram.com/reels/DEGADWAPPEy/) and on your bike.*

<p><img src="docs/divider.png" width="100%" height="1" alt=""></p>

<div align="justify">

Native-feeling extensions for the Hammerhead Karoo: zone-colored data fields, the climbs ahead, and your route colored by grade. See [everything Barberfish adds](https://barber.fish/features/) and [how to install it](https://barber.fish/install/) on barber.fish.

</div>

<p>
  <a href="https://barber.fish"><img src="docs/buttons/site.png" height="34" alt="Visit barber.fish"></a>
  <a href="https://github.com/jpweytjens/barberfish/releases/latest/download/barberfish.apk"><img src="docs/buttons/download.png" height="34" alt="Download APK"></a>
</p>

<table>
  <tr>
    <td align="center"><a href="https://barber.fish/gallery/"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/hud_sparkline_night.jpg"><img src="docs/screenshots/hud_sparkline_day.jpg" width="260" alt="Map page with a 3-column HUD, the elevation profile, and the route drawn as a grade-colored band with chevrons up the Molenberg"></picture></a></td>
    <td align="center"><a href="https://barber.fish/gallery/"><picture><source media="(prefers-color-scheme: dark)" srcset="docs/screenshots/barberfish_fields_night.jpg"><img src="docs/screenshots/barberfish_fields_day.jpg" width="260" alt="Data page with a 3-column HUD, the elevation profile on a rolling descent, grade, elapsed time, both average speeds, route overview, and ride remaining"></picture></a></td>
  </tr>
</table>

</div>

## Installing Barberfish+

1. On your phone, download the latest Barberfish+
   [barberfish.apk](https://github.com/Aryeh95/barberfish/releases/latest/download/barberfish.apk).
2. Sideload it as [barber.fish/install](https://barber.fish/install/) describes for the official
   app. Barberfish+ installs next to the official Barberfish rather than over it, and updates from
   its own channel.

## Credits

- [Ki2](https://github.com/valterc/ki2) (MIT licence, copyright 2022 Valter C.): the look of
  Barberfish+'s shift overlay and the way it draws over the ride screen

## Contributing

Bug reports, feature requests and pull requests are welcome. New features reach [Betafish](https://github.com/jpweytjens/Betafish), the beta channel, first. Extension developers can use the same code to draw their own fields: see [Building on Barberfish](https://barber.fish/developers/).
## Highlights

- A 3- or 4-column HUD [groups any fields side by side](docs/hud.md), with zone coloring, smoothing, and formatting set per slot.
- Eight [Double fields](docs/double-fields.md) fit two of those slots in one cell, side by side or stacked, labelled by icon, header, both, or not at all.
- With a route loaded, the [elevation profile](docs/elevation-profile.md) shows the terrain ahead or, in Climbs mode, [frames each climb foot to summit](docs/gallery.md#climbs-mode).
- [Overview](docs/elevation-profile.md#the-overview-field) draws the whole route with a dot for where you are, and Ride Remaining shows the distance, climbing and (optionally) descent left.
- The grade map [colors the route on the map page by grade](docs/grade-map.md), with direction chevrons on top. It is in beta.
- Grade is [fitted to the road rather than the clock](docs/algorithms.md#grade): steady at any speed, and unmoved by a stop, a pause at a light, or barometer drift while you wait.
- Zone and grade coloring as colored text or a filled cell, with [palettes from other bike computers and training apps](docs/color-palettes.md).
- [Threshold coloring](docs/data-fields.md#thresholds) for speed, average speed, and cadence, against a fixed target, a min/max range, or your own running average.

The [gallery](docs/gallery.md) shows more of Barberfish on the Karoo. The [documentation index](docs/README.md) lists every guide.

## Data fields

52 fields across twelve categories: power, heart rate, speed, cadence, wind, climbing, navigation, time, ETA, daylight, the HUD, and the Double fields. The [data fields](docs/data-fields.md) page lists each field's palette, threshold, format, and smoothing options.

![Every Barberfish field, rendered as it appears in the Karoo field picker](docs/screenshots/all_fields.png)

## Color palettes

The Barberfish grade palette colors descents as well as climbs, where most palettes stop at flat, in [even perceptual steps](docs/color-palettes.md#perceptually-uniform-palettes). The [palettes page](docs/color-palettes.md) has the full set, including palettes matching other bike computers and training apps, each kept legible in both themes.

![Barberfish grade palette in both themes and fill mode](docs/palettes/palette-grade-barberfish.svg)

## Configuration

Every field is set up in the Barberfish app on your Karoo, with live previews. Changes apply mid-ride.

<img src="docs/screenshots/hud_config.jpg" alt="HUD config with a 4-column live preview and the Power column selected, its data field, smoothing, and zone color options below" width="480">

## Compatibility

Tested back to firmware 1.618.2377.20 on Karoo 3 and 1.613.2351.12 on Karoo 2. Newer firmware is expected to keep working unless Hammerhead introduces breaking changes to the extension SDK.

Theme, units, and zones follow your Karoo automatically; Karoo's Data Field Design settings do not. [Match Barberfish to your Karoo](docs/matching-karoo.md) shows how to mirror them.

## Installation

1. On your phone, download the latest [barberfish.apk](https://github.com/Aryeh95/barberfish/releases/latest/download/barberfish.apk).
2. Sideload it:
   * Karoo 3: share the downloaded APK to the Hammerhead companion app, following [Hammerhead's sideloading instructions](https://support.hammerhead.io/hc/en-us/articles/31576497036827-Karoo-Extension-Sideloading).
   * Karoo 2: install from a computer following [DC Rainmaker's instructions](https://www.dcrainmaker.com/2021/02/how-to-sideload-android-apps-on-your-hammerhead-karoo-1-karoo-2.html).
3. Add Barberfish fields to a data page like any native field, [from your profile](https://support.hammerhead.io/hc/en-us/articles/25601814671259-Karoo-OS-Customising-Profiles): they are listed under Extensions.

### Beta builds

New features reach [Betafish](https://github.com/jpweytjens/Betafish), the beta channel, before they ship here. Betas are less tested, so expect rough edges. A beta replaces your stable install and carries your settings over, and later betas arrive as regular updates in the Karoo's extension manager.

Betafish is the beta of the official Barberfish, not of Barberfish+: it does not update Barberfish+, and it does not carry Barberfish+'s additions or settings. Barberfish+ updates come from [this fork's releases](https://github.com/Aryeh95/barberfish/releases).

## Credits

- [karoo-ext](https://github.com/hammerheadnav/karoo-ext): the official Hammerhead SDK for building Karoo extensions
- [Ki2](https://github.com/valterc/ki2) (MIT licence, copyright 2022 Valter C.): the look of Barberfish+'s shift overlay and the way it draws over the ride screen
- [awesome-karoo](https://github.com/timklge/awesome-karoo): a curated list of Karoo extensions and resources
- [Hammerhead Visual Data Field System](https://www.figma.com/design/Adr23SlulPNE2RBu1VI28C/%3CH%3E-Visual-Data-Field-System?node-id=1-64&p=f): the Figma design guide used to match the native Karoo look and feel
- [Edward Tufte](https://www.edwardtufte.com/): the sparkline behind the elevation profile
- The Karoo community on [Reddit](https://www.reddit.com/r/Karoo/) and the [Hammerhead forums](https://support.hammerhead.io/hc/en-us/community/topics): feedback and suggestions

## Contributing

Bug reports, feature requests and pull requests are welcome on [GitHub](https://github.com/jpweytjens/barberfish), especially on the grade map while it is in beta. Issues with the Barberfish+ additions listed at the top belong on [this fork](https://github.com/Aryeh95/barberfish/issues) instead.

### For extension developers

[`BarberfishView`](app/src/main/kotlin/com/jpweytjens/barberfish/datatype/BarberfishView.kt) and [`BarberfishDataType`](app/src/main/kotlin/com/jpweytjens/barberfish/datatype/BarberfishDataType.kt) reimplement the native Karoo data field look and feel, with variable font sizes and control over the fill color behind the label and icon. The [developer docs](docs/README.md#for-developers) cover the architecture, the SDK findings, and the Karoo 2 quirks.

## License

[Apache License 2.0](LICENSE). The app also packages valhalla-mobile with Valhalla and the libraries compiled into it, NanoHTTPD, QR Code generator, and icons from Material Symbols, each under its own license; their notices are in [THIRD_PARTY_NOTICES.txt](app/src/main/assets/THIRD_PARTY_NOTICES.txt).

Hammerhead and Karoo are trademarks of SRAM, LLC. Barberfish is an independent project, not made, endorsed or supported by Hammerhead or SRAM. Other product names, such as those behind the color palettes, are trademarks of their owners, who have no part in Barberfish either.
