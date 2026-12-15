# ColorViewer

See how rare your leather armour colours are, and turn your pieces into complete sets and fades. A Fabric mod for Hypixel SkyBlock, on Minecraft 26.2 and 26.3.

## The idea

Every dyed leather piece in SkyBlock has a hex colour. ColorViewer compares it with the colours collectors look for and tells you how close it is: the closer, the better its tier (PERFECT, then T0 to T3 for Seymour pieces). It also recognises exotics and Crystal, Fairy, Spook, Glitched and Bleached pieces.

Open your chests while a scan runs and the mod remembers every piece you own. From there, it shows which sets and fades you can already finish, and keeps a list of the pieces you still need.

![A piece's grade beside its tooltip](docs/images/card.png)

## What you can do

### Build sets: Set builder

![Choosing the pieces of a set](docs/images/set-builder.png)

See every armour set your pieces can complete, fill each slot with your closest piece in one click, and save the set to track what it still needs.

### Make fades: Custom fade

![Designing a fade from helmet to boots](docs/images/custom-fade.png)

Choose the colours of the helmet and the boots: the mod fills in the steps between and tells you how many of those fades you can make with what you own.

### Track what you need: Missing list

![The pieces still to find](docs/images/missing.png)

One list of every piece you are hunting, from your saved sets or added by hand, ready to copy for a seller.

### Admire your collection: Hexpedia

![Your pieces sorted as a rainbow](docs/images/hexpedia.png)

All your pieces laid out as items and sorted like a rainbow, with your sets side by side in their own tab. Hover one to see its hex and its grade.

### Open a Seymour piece: the reveal

![A Seymour piece revealed like a case opening](docs/images/reveal-case.png)

When you buy a piece from Seymour, the colours roll by with their tiers and stop on yours, like opening a case.

### Make it yours: Settings

![The display settings](docs/images/settings.png)

Pick how colours are compared, how good pieces stand out in chests, how a new Seymour piece is revealed, and which words to look for in hexes.

## Useful commands

| Command | What it does |
| --- | --- |
| `/cv` | Opens the menu |
| `/cv scan start` | Records the chests you open (`/cv scan stop` to stop) |
| `/cv sets` | Opens the Set builder |
| `/cv missing` | Opens the Missing list |
| `/cv hexpedia` | Opens the Hexpedia |
| `/cv config` | Opens the settings |
| `/cv locate <hex>` | Shows where a colour is in your storage |
| `/cv clear` | Turns the highlights off |
| `/cv help` | Explains everything else |
