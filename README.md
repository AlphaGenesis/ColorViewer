# ColorViewer

A client-side Fabric mod for Hypixel SkyBlock that grades leather armour colours: Seymour pieces, exotics, Crystal, Fairy, Spook, Glitched and Bleached.

## Features

- **Tooltips and info card**: each piece's kind and hex, its closest Seymour colour with the ΔE and tier (PERFECT, T0 to T3, fades), and its hex patterns (words, AxBxCx, paired…).
- **Coloured slot backgrounds** for rare pieces in chests, your inventory and profile viewers.
- **Collection**: scan your chests to record your pieces, per SkyBlock profile.
- **Set builder**: the sets your pieces can complete, per kind; save sets and track the pieces they still need.
- **Custom fade**: pick a colour for each piece (yours, a colour wheel or a kind's palette) and see the fade between them. Copy it as `/armor hexes: …`.
- **Smart fade**: every fade of four pieces you own, within a ΔE range.
- **Wanted list**: the pieces you are looking for, exported as text.
- **Compare**: paste someone's list and find your pieces that match it, by ΔE or by AxBxCx pattern.
- **Exports**: your collection, or a selection to sell, as text or as a sheet for Google Sheets.
- **Locate**: highlights pieces in your containers, with a waypoint on chests in the world.

Open the menu with `/colorviewer`.

| Command | What it does |
| --- | --- |
| `/colorviewer` | Opens the menu |
| `/colorviewer sets` | Opens the set builder |
| `/colorviewer bounty` | Opens the wanted list |
| `/colorviewer config` | Opens the settings |
| `/colorviewer scan start` / `stop` | Starts or stops recording the chests you open |
| `/colorviewer clear` | Removes highlights and waypoints |
| `/colorviewer refresh` | Downloads the colour lists again |

## Requirements

- Minecraft 26.2 or 26.3: each has its own jar (`colorviewer-<version>+26.2.jar`, `+26.3.jar`)
- Fabric Loader 0.20.1 or later
- Fabric API
- Java 25

## Network access

At launch, the mod downloads the colour data it grades against. It downloads data only, never code, and caches it for offline use. The sources are:

- the Hypixel API (`api.hypixel.net`, SkyBlock items);
- the NotEnoughUpdates item repository (GitHub);
- SeymourAnalyzer's colour list (GitHub).

The mod sends nothing about you or your items. Everything it records (your collection, sets, exports) stays in `config/colorviewer/`.

## Building

```sh
./gradlew build                                                              # Minecraft 26.2
./gradlew build -Pminecraft_version=26.3 -Pfabric_api_version=0.169.0+26.3  # Minecraft 26.3
```

The jars are written to `build/libs/`. Minecraft 26.3 moved classes the mod uses, so one jar cannot serve both versions; the code is the same. Run `./gradlew test` for the unit tests and `./gradlew runClientGameTest` for the in-game screen tests.

## Credits

- Seymour fade stages, extra colours and hex word weights come from [SeymourAnalyzer](https://github.com/Schnerry/SeymourAnalyzerFabric) by Schnerry (GPL-3.0).
- Item data comes from the [NotEnoughUpdates repository](https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO) and the Hypixel API.
- Colour names come from the [xkcd colour survey](https://xkcd.com/color/rgb.txt) (CC0).

Not affiliated with Hypixel or Mojang.

## License

[GPL-3.0-or-later](LICENSE).
