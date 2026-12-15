package dev.colorviewer.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Names for a set from its colours, as a landscape or a place of SkyBlock: what its top looks like, then what stands at its
 * bottom ("Icy Mountain": pale ice on the helmet, grey stone on the boots).
 */
public final class SetNames {
	/** Colours that look alike: some of their hexes, how a top in them is called, and what a bottom in them is. */
	private record Theme(String hexes, String tops, String bottoms) {}

	private static final List<Theme> THEMES = List.of(
		new Theme("FFFFFF F2F2F2 E6E6E6", "Snowy,Ivory,Winter,Pale,Pure,Blank,Angelic,Hallowed", "Blizzard,Snowfield,Cloud,Avalanche,Snowdrift,Heaven,Halo,Jerry Island"),
		new Theme("D5F3FA B5EEF0 9FE8DC A8D8F0", "Icy,Frozen,Glacial,Frosty,Arctic,Polar,Chilled,Crystalline", "Glacier,Iceberg,Frost,Tundra,Ice Cave,Frozen Lake,Ice Spire,Permafrost"),
		new Theme("CFCFCF B0B0B0", "Misty,Silver,Foggy,Cloudy,Hazy,Pearl,Moonlit,Ghostly", "Mist,Summit,Peak,Mithril,Fog,Spirit,Moonrise,Haze"),
		new Theme("909090 707070 555555", "Stormy,Stony,Dwarven,Ashen,Iron,Granite,Rugged,Weathered", "Mountain,Cliff,Peak,Quarry,Mines,Forge,Boulder,Crag"),
		new Theme("3C3C3C 303540", "Smoky,Gloomy,Withered,Grim,Sooty,Charred,Haunted,Leaden", "Cavern,Crypt,Catacombs,Coal Mine,Ashes,Ruins,Tomb,Spider Den"),
		new Theme("000000 141414", "Shadow,Midnight,Obsidian,Wither,Dark,Pitch,Eclipse,Nightfall", "Abyss,Night,Void,Obsidian,Eclipse,Nightmare,Shadows,Oblivion"),
		new Theme("6B0F0F 450808", "Infernal,Bloody,Hellish,Crimson,Wicked,Sanguine,Demonic,Damned", "Nether,Stronghold,Bloodmoon,Hellfire,Bastion,Isle,Brimstone,Netherrack"),
		new Theme("E02020 B01818 FF0000", "Blazing,Scarlet,Fiery,Ruby,Red,Raging,Searing,Flaming", "Volcano,Inferno,Ruby,Magma,Blaze,Pyre,Flame,Furnace"),
		new Theme("F07818 FF5A00 C85010", "Molten,Burning,Autumn,Amber,Copper,Smouldering,Fiery,Rusty", "Lava,Ember,Sunset,Wildfire,Magma Fields,Bonfire,Forge,Embers"),
		new Theme("FFC020 E0A010", "Golden,Radiant,Royal,Gilded,Regal,Honeyed,Opulent,Lucky", "Treasure,Sunrise,Topaz,Gold Mine,Crown,Vault,Hoard,Throne"),
		new Theme("FFF040 FFFF00 FFF590", "Sunny,Shining,Bright,Lemon,Dazzling,Electric,Golden,Cheerful", "Sunflower,Lightning,Daylight,Sun,Daffodil,Spark,Zenith,Beacon"),
		new Theme("E5D3A0 C8B480", "Sandy,Dusty,Sunbaked,Arid,Parched,Bleached,Dry,Wheaten", "Dunes,Desert,Oasis,Pyramid,Mirage,Badlands,Farm,Hay Bale"),
		new Theme("8A5A2A 6B4420", "Earthen,Oaken,Rustic,Leathery,Woody,Spruce,Copper,Bronze", "Canyon,Burrow,Barn,Mesa,Lodge,Cabin,Mill,Trail"),
		new Theme("3A2412 28180C", "Muddy,Gnarled,Buried,Rotten,Dark Oak,Decayed,Rooted,Sodden", "Hollow,Roots,Cave,Thicket,Bog,Dungeon,Mudflat,Den"),
		new Theme("F0B090 E89878", "Dawning,Coral,Peachy,Warm,Rosy,Apricot,Salmon,Glowing", "Dawn,Coral Reef,Sunset,Dusk,Shore,Seashell,Afterglow,Beach"),
		new Theme("90F030 B8FF60", "Toxic,Spring,Slimy,Lively,Acid,Zesty,Sprouting,Lime", "Meadow,Slime,Bamboo,Sprout,Garden,Hive,Clover,Lilypad"),
		new Theme("20A030 00FF00 40C040", "Verdant,Wild,Emerald,Leafy,Lush,Green,Feral,Sylvan", "Jungle,Forest,Grove,Garden,Canopy,Woods,Park,Treehouse"),
		new Theme("154A1C 0C3010", "Overgrown,Ancient,Mossy,Deep,Primeval,Shaded,Elder,Dense", "Thicket,Wilds,Undergrowth,Old Forest,Wildwood,Taiga,Pines,Hideout"),
		new Theme("707020 505018 8A8A48", "Swampy,Murky,Forgotten,Olive,Stagnant,Boggy,Mouldy,Drab", "Swamp,Marsh,Bayou,Ruins,Mire,Fen,Wetlands,Mangrove"),
		new Theme("A8E8B0 80D8A0", "Minty,Jade,Fresh,Pastel,Herbal,Breezy,Soft,Celadon", "Glade,Jade,Spring,Pasture,Mint,Clearing,Field,Valley"),
		new Theme("108080 0A5A60 30A090", "Sunken,Prismarine,Tidal,Teal,Abyssal,Briny,Marine,Coastal", "Lagoon,Monument,Reef,Grotto,Shipwreck,Atoll,Cove,Kelp Forest"),
		new Theme("20E0E0 00FFFF", "Crystal,Diamond,Tropical,Gleaming,Aqua,Glassy,Clear,Shimmering", "Diamond,Waterfall,Springs,Hollows,Geode,Fountain,Cascade,Oasis"),
		new Theme("80B8FF 60A0E8", "Heavenly,Azure,Windy,Skyborne,Airy,Celestial,Breezy,Floating", "Sky,Horizon,Breeze,Sky Isles,Cloudtop,Updraft,Zephyr,Aurora"),
		new Theme("2050E0 0000FF 1838A0", "Oceanic,Sapphire,Lapis,Royal Blue,Cobalt,Torrential,Deep,Indigo", "Ocean,Tide,Sapphire,Deep Sea,Whirlpool,Tsunami,Harbor,Bay"),
		new Theme("101850 0A0F30", "Abyssal,Starry,Moonlit,Nocturnal,Cosmic,Astral,Sleepless,Silent", "Trench,Night Sky,Depths,Black Lagoon,Galaxy,Starfall,Nebula,Cosmos"),
		new Theme("8020C0 6A189A A050E0", "Ender,Amethyst,Arcane,Mystic,Violet,Royal,Eldritch,Spectral", "End,Dragon,Amethyst,Portal,Lair,Spellbook,Altar,Enchanting"),
		new Theme("46085E 2E0A48", "Void,Cursed,Twilight,Umbral,Shrouded,Dusky,Sinister,Hexed", "Rift,Dragon Nest,Sepulture,Ender Altar,Shrine,Coven,Dusk,Abyss"),
		new Theme("C8A8F0 B88BC9 F0E0FF", "Dreamy,Lavender,Enchanted,Lilac,Ethereal,Faint,Wistful,Soft", "Dream,Lavender,Twilight,Mirage,Reverie,Haven,Fairy Ring,Lullaby"),
		new Theme("FF80C0 E86AA8", "Cherry,Blooming,Fairy,Pink,Candy,Lovely,Flirty,Bubbly", "Blossom,Fairy Grotto,Sakura,Valentine,Bubblegum,Candyland,Rosebush,Heart"),
		new Theme("FFD0E0 F8B8CC", "Blushing,Petal,Sweet,Rose,Tender,Pastel,Gentle,Powdered", "Petals,Rosy Dawn,Cotton Candy,Tea Party,Peony,Bouquet,Cupcake,Rosegarden"),
		new Theme("E010B0 FF00FF A01070", "Jasper,Magic,Vivid,Neon,Fuchsia,Wizard,Glittering,Psychic", "Jasper,Orchid,Portal,Fairy Grotto,Wizard Tower,Rift,Carnival,Prism"));

	private SetNames() {}

	/**
	 * Every name these colours (helmet to boots) give: what the first looks like with what the last one is, from the two
	 * looks nearest to each, the nearest first.
	 */
	public static List<String> of(List<String> hexes) {
		Set<String> out = new LinkedHashSet<>();
		for (Theme t : themes(hexes.getFirst())) for (String top : t.tops().split(","))
			for (Theme b : themes(hexes.getLast())) for (String bottom : b.bottoms().split(","))
				if (!bottom.startsWith(top) && !top.startsWith(bottom)) out.add(top + " " + bottom); // not "Jade Jade"
		return List.copyOf(out);
	}

	/** The two looks nearest to a colour, the nearest first. */
	private static List<Theme> themes(String hex) {
		return THEMES.stream().sorted(Comparator.comparingDouble(t -> Arrays.stream(t.hexes().split(" ")).mapToDouble(h -> ColorMath.deltaE(h, hex)).min().orElseThrow()))
			.limit(2).toList();
	}
}
