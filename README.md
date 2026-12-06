# ColorViewer

A client-side Fabric mod for Hypixel SkyBlock that grades leather armour colours: Seymour pieces, exotics, Crystal, Fairy, Spook, Glitched and Bleached.

> The screenshots below are placeholders taken from the mod's automated tests.

![The ColorViewer menu](docs/images/home.png)

Open the menu with `/colorviewer`. Each section's tile shows what is ready: sets you can complete, fades you own, pieces you are looking for.

## Features

### Info card and tooltips

![The info card next to a tooltip](docs/images/card.png)

Hover a leather piece and a card opens next to its tooltip. You can drag and resize it.

- **Seymour pieces**: the closest colour, its ΔE and ABS, and the tier (PERFECT, T0, T1, T2, T3, or a fade stage). Hold Shift to see the other colours close to it.
- **Exotic, Crystal, Fairy, Spook, Glitched and Bleached pieces**: the kind, the colour family and its rank, and the creation date.
- **Cleanliness**: HYPERCLEAN, CLEAN (enchantments only) or CER (a reforge, maybe enchantments). Only what the piece shows counts: anvil uses and a reforge its name no longer wears are ignored. A modified piece lists its visible changes (recombobulator, stars, gemstones…).
- **Hex patterns**: words (FADE, BEEF…), AxBxCx, paired, repeating, palindrome, quad, quint and sextuple.
- **Tooltip**: a line above the hex names the piece's kind.
- **Slot backgrounds**: rare pieces get a background in their tier's or kind's colour, in chests, in your inventory and in profile viewers.

### Seymour reveal

![The chest reveal](docs/images/reveal.png) ![The roulette reveal](docs/images/reveal-roulette.png)

When you buy a piece from Seymour, an animation reveals its colour and its tier. Choose the style in the settings: Chest, Roulette, Case or Colour shift. You can also try it on a piece of a random colour.

### Set builder

![The set builder with the 3D preview](docs/images/set-builder.png)

The sets your pieces can complete, for each kind you own: Seymour, Exotic, Crystal, Fairy, Spook, Glitched and Bleached.

- Sets are grouped by category, with your progress on each.
- **Best Match** picks the closest piece you own for each slot, within the max ΔE.
- **Save** a set to follow it. Its missing pieces go to the wanted list. Save another copy with **+**.
- **Preview** the set in 2D, or in 3D on your own skin (drag to turn it).
- **Highlight** outlines the set's pieces in your containers.
- Hide the 1-piece and 2-piece sets in its settings.

### Custom fade

![A custom fade](docs/images/custom-fade.png)

Build a fade from the helmet to the boots.

- Pick a colour for each piece: one of your hexes, a colour on the wheel, or a colour from the kind's palette (Crystal, Fairy, Spook, Glitched).
- Pieces without a colour are worked out in equal steps between the pieces around them ("auto").
- Each of your hexes shows how many of the fade's other pieces you own. Green means you own them all.
- Tick the pieces the set has (a set without a helmet…). The **×** clears a piece's colour.
- **Save** the fade in that kind's custom sets. **Copy** puts `/armor hexes: DF2203 D8422F CF5850 C26A71` in your clipboard.
- For Seymour, choose which tiers and hex patterns of your pieces the fade may use.

### Smart fade

![The smart fade in 3D](docs/images/smart-fade.png)

Every fade of four pieces you own, from the helmet to the boots.

- Set the ΔE range of each step and the direction (dark to bright, or bright to dark).
- Fades are grouped by their largest step. The list shows each step's ΔE.
- **Check for sets** searches again and also finds fades along a straight line. The most even one comes first.

### Collection

![The collection with its tag filter](docs/images/collection.png)

Every piece you scanned, for each SkyBlock profile.

- Search by hex or name. `x` matches any digit: `CxCxCx`.
- Filter by kind and by tags (hex patterns, runs, words, exact matches, duplicates), and sort.
- A bar shows how your Seymour pieces spread over the tiers.
- Select pieces to export them: as text, or copied for Google Sheets with each hex on its own colour.

### Wanted list

![The wanted list](docs/images/wanted.png)

The pieces you are looking for: those you added, and the missing pieces of your saved sets.

- Edit a hex or its tiers right on the line.
- Export the list as text, or copy it for Google Sheets.

### Compare

![Comparing a pasted list](docs/images/compare.png)

Copy someone's list (a buyer's post, a Seymour café listing) and press **Paste list**.

- The mod reads hexes, AxBxCx patterns (`7x7x7x`) and the slot named on each line.
- It matches your pieces by ΔE (with a slider) or by AxBxCx family.
- **Locate** shows where your matching pieces are.

### Locate

![A waypoint on a chest](docs/images/locate.png)

Locate outlines pieces in your containers and says in the chat where each one was last seen. A piece last seen in a chest of the world also gets a waypoint there, with its coordinates. It stays until you run `/colorviewer clear`.

### Scan

Open your chests and backpacks while a scan runs, and the mod records the leather pieces in them in your collection.

### Settings

![The settings](docs/images/settings.png)

- Match fade dye stages, and spot hex patterns, or turn either off.
- Look up any hex: its AxBxCx and its closest colours, with their tier and ΔE.
- Choose the reveal style, and the size of the interface.
- Refresh the colour list, open the mod's folder, or delete the collection.
- Switch between your SkyBlock profiles at the bottom of the sidebar.

## Commands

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
