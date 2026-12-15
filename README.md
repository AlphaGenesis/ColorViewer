# ColorViewer

A client-side Fabric mod for Hypixel SkyBlock that grades leather armour colours: Seymour pieces, exotics, Crystal, Fairy, Spook, Glitched and Bleached.

> The screenshots below are placeholders taken from the mod's automated tests.

![The ColorViewer menu](docs/images/home.png)

Open the menu with `/colorviewer`, or `/cv` for short. Home shows your numbers: pieces, complete sets, missing pieces (and how many you already own), fades ready; how your Seymour pieces spread over the tiers, your pieces by kind, your best pieces. Click a number to open its section.

## Features

### Info card and tooltips

![The info card next to a tooltip](docs/images/card.png)

Hover a leather piece and a card opens next to its tooltip. You can drag and resize it.

- **Seymour pieces**: the ΔE formula in use, the closest colour (its hex and its name) with its ΔE and ABS, and the tier (PERFECT, T0, T1, T2, T3, or a fade stage). Hold Shift to see the next closest colours, shown the same way.
- **Exotic, Crystal, Fairy, Spook, Glitched and Bleached pieces**: the kind, the colour family and its rank, and the creation date.
- **Cleanliness**: HYPERCLEAN, CLEAN (enchantments only) or CER (a reforge, maybe enchantments). Only what the piece shows counts: anvil uses and a reforge its name no longer wears are ignored. A modified piece lists its visible changes (recombobulator, stars, gemstones…).
- **Hex patterns**: AxBxCx, paired, repeating, palindrome, quad, quint and sextuple, in violet, then words on a green background (FADE, BEEF, your own…). A hex that has both shows both: `BBEEFF` is Paired and BEEF.
- **Tooltip**: a Seymour piece shows its hex in its own colour, then the closest colour and how far it is. Hold **Tab** to compare it with your collection: your 5 closest Seymour pieces, `#BC7E67 | ΔE 1.36 | ABS 2 | Hat`. For the other kinds, a line above the hex names the kind.
- **Slot backgrounds**: rare pieces get a background in their tier's or kind's colour, violet for a hex pattern, green for a word, in chests, in your inventory and in profile viewers. A piece with two of them has the second in its corner: a T1 that is also AxBxCx is pink with a violet corner.

### Seymour reveal

![The chest reveal](docs/images/reveal.png) ![The roulette reveal](docs/images/reveal-roulette.png)

When you buy a piece from Seymour, an animation reveals its colour and its tier. Choose the style in the settings: Chest, Roulette, Case or Colour shift. You can also try it on a piece of a random colour.

### Set builder

![The set builder](docs/images/set-builder.png)

The sets your pieces can complete, for each kind you own: Seymour, Exotic, Crystal, Fairy, Spook, Glitched and Bleached.

- Sets are grouped by category, with your progress on each.
- **Best Match** picks the closest piece you own for each slot, within the max ΔE.
- Rename a custom set or a saved copy at its top right. The **dice** there picks a name from its colours, never one a set already had, and goes through them all before it repeats one.
- **Save** a set to follow it. Its missing pieces go to the Missing list. Save another copy with **+**.
- **Preview** the set in 2D, or in 3D on your own skin (drag to turn it).
- **Highlight** outlines the set's pieces in your containers.
- Hide the 1-piece and 2-piece sets in its settings.
- **Saved sets** lists every set you saved. Click a column's name to sort by it (pieces missing, name, database), again to reverse it, a third time for newest first. Filter to the sets still missing pieces. A set that holds a piece another one holds too says **Shared**: click it to keep the piece in that set, and the other set's slot goes back to Missing.

### Custom fade

![A custom fade](docs/images/custom-fade.png)

Build a fade from the helmet to the boots.

- Pick a colour for each piece: one of your hexes, a colour on the wheel, or a colour from the kind's palette (Crystal, Fairy, Spook, Glitched).
- In the wheel's hex field, an `x` stands for any digit: `0x0x0x` picks your piece closest to it within the max ΔE. If you have none, the wheel moves to that shade.
- Pieces without a colour are worked out in equal steps between the pieces around them ("auto").
- Each of your hexes shows how many fades it makes with pieces you all own (99+ past 99), in green, or a red 0. Before the other end has a colour, it counts with each of your hexes for it.
- The colour family buttons show how many such fades their hexes make, in green when there is at least one.
- The **max ΔE** is how far each piece may be from the colour its slot wants.
- Tick the pieces the set has (a set without a helmet…). The **×** clears a piece's colour, the bin under the preview clears them all.
- Name the fade under its preview, or press the **dice**: it picks a name from the fade's colours (pale ice down to grey stone: "Icy Mountain"). Once saved, the same field renames it.
- **Save** the fade in that kind's custom sets. **Copy** puts `/armor hexes: DF2203 D8422F CF5850 C26A71` in your clipboard.
- For Seymour, choose which tiers and hex patterns of your pieces the fade may use.
- **Import list** makes the fades with someone else's pieces. Copy their export (text or Google Sheets, or any list with a piece and its hex on each line), then **Paste their list**. Use **Their list** alone, or **Both lists** together: their pieces are in blue, on Smart fade too.
- Save a fade made with their pieces, and those you do not own go to the Missing list in their exact hex. Export them from there to the person who sells them.

### Smart fade

![The smart fades and their steps](docs/images/smart-fade.png)

Every fade whose pieces you all own: exactly the fades Custom fade counts, with the same max ΔE and the same pieces in the set.

- Show dark to bright, bright to dark, or both (the default).
- The colours at the top keep only the fades whose first piece is in that family.
- Fades are grouped by their largest step. The list shows each step's ΔE, the fades closest to their line first.

### Collection

![The collection with its tag filter](docs/images/collection.png)

Every piece you scanned, for each SkyBlock profile.

- Search by hex or name. `x` matches any digit: `CxCxCx`.
- Filter by kind, piece and tags (hex patterns, runs, words, exact matches, duplicates).
- Click a column's name to sort by it (piece, AxBxCx, tier, location), again to reverse it, a third time for newest first.
- A bar shows how your Seymour pieces spread over the tiers.
- The search finds words too, fake ones included: `decade` finds `D3CAD3`.
- Select pieces to export them: as text, or copied for Google Sheets with each hex on its own colour.
- Select pieces and press **Locate** to see where they are.

### Hexpedia

![Your sets in the Hexpedia, side by side](docs/images/hexpedia.png)

Your pieces and sets as items, to see their colours at a glance (`/cv hexpedia`, or Collection › Hexpedia).

- **Collection**: every piece of the profile in a grid of slots, scrolling down.
- **Sets**: each saved set as a column of armour slots, helmet to boots, the sets side by side and scrolling across. A slot still missing its piece is tinted with the colour wanted.
- **Gradient** (first) or **Newest**: the gradient goes round the colour wheel in bands, each by lightness so the dark pieces sit together, then the greys and near blacks from dark to light. Click the order again to reverse it.
- **Kinds**: show only the kinds you tick (Seymour, Exotic…).
- At the foot, each colour's share of the pieces shown, in words and as a bar.
- Hover a piece for its card: hex, name, tier and closest colour, tags, where it is.

### Missing

![The Missing list](docs/images/missing.png)

Under List, the pieces you are looking for: those you added, and the missing pieces of your saved sets.

- Edit a hex or its tiers right on the line. T0, T1 or T2 over the column sets that tier on every piece shown; again, on none.
- Filter by database and piece. Click a column's name to sort by it (piece, AxBxCx, where it comes from), again to reverse it, a third time for newest first.
- A piece you already own that meets a line says **owned**. **Take them off**, at the bottom, puts each one in its saved set and takes the pieces you added off the list.
- Export the list as text, or copy it for Google Sheets: a line per piece, `Boots	#EABAFA - ExBxFx`.

### Find pieces

![Finding the pieces of a list](docs/images/find.png)

Under List, copy a list (text, or cells of Google Sheets) with a piece and its hex on each line, then press **Paste list**.

- Your pieces of the same hex light up in your containers, and the chat says where each one is.
- In Hypixel's Storage, the ender chest pages and backpacks that hold them light up too. A piece last seen in a chest of the world gets a waypoint.
- A piece of the list you never scanned lights up wherever you open it.
- Click a column's name to sort the list by it.
- **Clear**, or `/colorviewer clear`, turns it all off.

### Compare

![Comparing a pasted list](docs/images/compare.png)

Copy someone's list (a buyer's post, a Seymour café listing) and press **Paste list**.

- The mod reads hexes, AxBxCx patterns (`7x7x7x`) and the slot named on each line.
- It matches your pieces, or your Missing list (what someone sells), by ΔE (with a slider) or by AxBxCx family.
- **Locate** shows where your matching pieces are.

### Locate

![A waypoint on a chest](docs/images/locate.png)

Locate rings pieces in your containers, in black and a colour that goes round the rainbow so no piece hides it, and says in the chat where each one was last seen. A piece last seen in a chest of the world also gets a waypoint there, with its coordinates. It stays until you run `/colorviewer clear`.

### Scan

Open your chests and backpacks while a scan runs, and the mod records the leather pieces in them in your collection.

### Settings

![The settings](docs/images/settings.png)

A tab per subject at the top. Each row says what it does, with its control at the right.

- **Grading**: the ΔE formula, CIEDE2000 (the default, closer to what the eye sees) or CIE76. The switch at the bottom of the sidebar does the same on every page; tiers, sets, fades and Missing all follow it, with the same limits. **Both ΔE** writes the two on the info card: `ΔE(76) 1.21 | ΔE(2000) 0.52 | ABS 4`. Fade stages and hex patterns can be turned off. Try any hex under them: its AxBxCx and its closest colours, with their tier and ΔE.
- **Display**: the size of the interface, the info window back to its place. How pieces are marked in containers: a fill, a circle, an outline or the item's own outline. Rare pieces and the pieces of your complete sets each have their own switch, a **Light** bar (whiter or darker) and an **Alpha** bar (0% hides the mark), with a preview. Your sets' pieces are marked in their own colour, or in one you pick on a colour wheel.
- **Gamble**: the reveal of each Seymour piece on or off, its style, and a preview that comes back to the settings.
- **Words**: the mod knows common words and slang (FACADE, BEEF, BASED…); add your own, 3 to 6 characters a hex can have (A to F, 0 to 9, or S for a 5: the field takes nothing else). The tab lists yours, then the mod's own: click a word to switch it off (grey) or on (green); the × on yours deletes it. Search one in the collection to find its pieces. A 3 also counts as E, a 4 as A and a 5 as S: a word that needs one is a **fake word** (`D3CAD3` is a fake DECADE), counted only while Fake words is on.
- **Data**: refresh the colour list, open the mod's folder, or delete the collection.

Switch between your SkyBlock profiles at the bottom of the sidebar.

### Help

The **?** next to the logo, or `/cv help`: how to start, every command, and what each tag means.

## Commands

| Command | What it does |
| --- | --- |
| `/colorviewer` | Opens the menu |
| `/colorviewer sets` | Opens the set builder |
| `/colorviewer missing` | Opens the Missing list |
| `/colorviewer hexpedia` | Opens the Hexpedia: your pieces and sets as items |
| `/colorviewer config` | Opens the settings |
| `/colorviewer help` | Opens the help: how to start, the commands, the tags |
| `/colorviewer scan start` / `stop` | Starts or stops recording the chests you open |
| `/colorviewer locate <hex>` | Lights up that hex (or a `0x0x0x` pattern) in your collection and containers, like Find pieces |
| `/colorviewer clear` | Removes highlights and waypoints |
| `/colorviewer refresh` | Downloads the colour lists again |

`/cv` does the same as `/colorviewer`, alone or with any of these words after it.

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
