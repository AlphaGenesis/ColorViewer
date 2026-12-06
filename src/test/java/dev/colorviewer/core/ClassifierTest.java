package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.colorviewer.core.Cleanliness.Badge;
import dev.colorviewer.core.Sources.Item;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ClassifierTest {
	static final Catalog C = Catalog.build(List.of(
		new Item("POWER_WITHER_CHESTPLATE", "Necron's Chestplate", "E7413C", "CHESTPLATE", "POWER_WITHER", "Dungeoneering", true),
		new Item("SPEED_WITHER_CHESTPLATE", "Maxor's Chestplate", "4A14B7", "CHESTPLATE", "SPEED_WITHER", "Dungeoneering", true),
		new Item("WITHER_CHESTPLATE", "Wither Chestplate", "000000", "CHESTPLATE", "WITHER", "Dungeoneering", true),
		new Item("SPEEDSTER_LEGGINGS", "Speedster Leggings", "E0FCF7", "LEGGINGS", "SPEEDSTER", "Combat", false),
		new Item("SHARK_SCALE_CHESTPLATE", "Shark Scale Chestplate", "002CA6", "CHESTPLATE", "SHARK_SCALE", "Fishing", false),
		new Item("RANCHERS_BOOTS", "Rancher's Boots", "000000", "BOOTS", "RANCHERS", "Farming", false),
		new Item("FAIRY_BOOTS", "Fairy's Boots", "FF00FF", "BOOTS", "FAIRY", "Combat", false)), List.of(), Known.load(), 1);

	static Kind kind(String id, String hex) {
		return Classifier.classify(id, hex, false, 0, C);
	}

	@Test
	void kinds() {
		assertEquals(Kind.SEYMOUR, kind("VELVET_TOP_HAT", "123456"));
		assertNull(kind("SPEEDSTER_LEGGINGS", "E0FCF7"));                 // its own colour
		assertEquals(Kind.EXOTIC, kind("SPEEDSTER_LEGGINGS", "000000"));
		assertEquals(Kind.BLEACHED, kind("SPEEDSTER_LEGGINGS", "A06540"));
		assertEquals(Kind.BLEACHED, kind("SPEEDSTER_LEGGINGS", null));
		assertEquals(Kind.CRYSTAL, kind("SPEEDSTER_LEGGINGS", "1F0030"));
		assertEquals(Kind.FAIRY, kind("SPEEDSTER_LEGGINGS", "FF99CC"));
		assertEquals(Kind.OG_FAIRY, kind("SPEEDSTER_LEGGINGS", "FF00FF"));
		assertEquals(Kind.SPOOK, kind("SPEEDSTER_LEGGINGS", "993399"));
		assertEquals(Kind.GLITCHED, kind("SHARK_SCALE_CHESTPLATE", "FFDC51"));
		assertNull(kind("RANCHERS_BOOTS", "CC5500"));                       // a normal variant
		assertNull(kind("FAIRY_BOOTS", "FF66FF"));                          // animated armor
		assertNull(kind("UNKNOWN_NEW_BOOTS", "000000"));                    // not in the snapshot
		assertNull(Classifier.classify("SPEEDSTER_LEGGINGS", "000000", true, 0, C)); // dyed by its owner
	}

	@Test
	void witherColours() {
		assertEquals(Kind.GLITCHED, kind("SPEED_WITHER_CHESTPLATE", "E7413C"));
		assertEquals(Kind.EXOTIC, Classifier.classify("SPEED_WITHER_CHESTPLATE", "000000", false, 1_600_000_000_000L, C));
		assertEquals(Kind.GLITCHED, Classifier.classify("SPEED_WITHER_CHESTPLATE", "000000", false, 1_700_000_000_000L, C));
	}

	@Test
	void badges() {
		assertEquals(Badge.HYPERCLEAN, Cleanliness.of(Map.of(), false, null).badge());
		assertEquals(Badge.CLEAN, Cleanliness.of(Map.of("enchantments", Map.of("protection", 5)), false, null).badge());
		assertEquals(Badge.CER, Cleanliness.of(Map.of("modifier", "fierce"), false, null).badge());
		assertEquals(Badge.CER, Cleanliness.of(Map.of("modifier", "fierce", "enchantments", Map.of("growth", 5)), false, null).badge());
		var starred = Cleanliness.of(Map.of("upgrade_level", 5), false, null);
		assertEquals(Badge.NONE, starred.badge());
		assertEquals(List.of("★×5"), starred.defects());
		assertEquals(List.of("HPB ×10 + Fuming ×3"), Cleanliness.of(Map.of("hot_potato_count", 13), false, null).defects());
		assertEquals(Badge.HYPERCLEAN, Cleanliness.of(Map.of("dungeon_item", 1), true, null).badge()); // dungeon by nature
		assertEquals(Badge.HYPERCLEAN, Cleanliness.of(Map.of("enchantments", Map.of()), false, null).badge());
		// Only what shows counts: anvil uses do not, nor a reforge the name no longer wears.
		assertEquals(Badge.HYPERCLEAN, Cleanliness.of(Map.of("anvil_uses", 3), false, null).badge());
		assertEquals(Badge.HYPERCLEAN, Cleanliness.of(Map.of("modifier", "fierce"), false, "Superior Dragon Chestplate").badge());
		assertEquals(Badge.CER, Cleanliness.of(Map.of("modifier", "fierce"), false, "Fierce Superior Dragon Chestplate").badge());
		assertEquals(Badge.CER, Cleanliness.of(Map.of("modifier", "pitchin"), false, "Pitchin' Farm Suit Helmet").badge());
	}
}
