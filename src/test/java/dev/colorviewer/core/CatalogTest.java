package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.colorviewer.core.Catalog.ArmorSet;
import dev.colorviewer.core.Sources.Item;
import dev.colorviewer.core.Target.Source;
import java.util.List;
import org.junit.jupiter.api.Test;

class CatalogTest {
	static final String HYPIXEL = """
		{"success":true,"items":[
		 {"material":"LEATHER_BOOTS","color":"139,0,0","name":"Arachne's Boots","category":"BOOTS","id":"ARACHNE_BOOTS",
		  "museum_data":{"category":"COMBAT","armor_set_donation_xp":{"ARACHNE":4}}},
		 {"material":"LEATHER_CHESTPLATE","color":"217,30,65","name":"Strong Dragon Chestplate","id":"STRONG_DRAGON_CHESTPLATE",
		  "museum_data":{"category":"COMBAT","armor_set_donation_xp":{"STRONG_DRAGON":4}}},
		 {"material":"LEATHER_LEGGINGS","color":"224,148,25","name":"Strong Dragon Leggings","id":"STRONG_DRAGON_LEGGINGS",
		  "museum_data":{"category":"COMBAT","armor_set_donation_xp":{"STRONG_DRAGON":4}}},
		 {"material":"LEATHER_BOOTS","color":"240,209,36","name":"Strong Dragon Boots","id":"STRONG_DRAGON_BOOTS",
		  "museum_data":{"category":"COMBAT","armor_set_donation_xp":{"STRONG_DRAGON":4}}},
		 {"material":"SKULL_ITEM","name":"Strong Dragon Helmet","id":"STRONG_DRAGON_HELMET"},
		 {"material":"FIREWORK_CHARGE","color":"1,2,3","name":"Mining Core","id":"MINING_CORE"},
		 {"material":"LEATHER_BOOTS","color":"0,0,0","name":"Rancher's Boots","id":"RANCHERS_BOOTS"}
		]}""";

	@Test
	void hypixelItems() {
		List<Item> items = Sources.parseHypixel(HYPIXEL);
		assertEquals(5, items.size()); // the head and the firework charge are not leather
		Item arachne = items.getFirst();
		assertEquals("8B0000", arachne.hex());
		assertEquals("BOOTS", arachne.slot());
		assertEquals("ARACHNE", arachne.set());
		assertEquals("RANCHERS", items.getLast().set()); // no museum data: id without its slot
	}

	@Test
	void garbageThrows() {
		assertThrows(Exception.class, () -> Sources.parseHypixel("<html>Please wait</html>"));
		assertThrows(Exception.class, () -> Sources.parseHypixel("{\"success\":false}"));
	}

	@Test
	void neuDyes() {
		List<Target> dye = Sources.parseNeuDye("§bAquamarine Dye", List.of("§8Combinable in Anvil", "", "§7Changes the color of an armor piece", "§7to §b#7FFFD4§7!"));
		assertEquals(List.of(new Target("Aquamarine Dye", "7FFFD4", Source.DYE)), dye);
		List<Target> fade = Sources.parseNeuDye("§cAurora Dye", List.of("§7Animates the color of an armor piece", "§7between §c#048F95§7 and §c#088D97§7!"));
		assertEquals(2, fade.size());
		assertEquals(new Target("Aurora Dye — stage 2", "088D97", Source.FADE), fade.get(1));
		assertTrue(Sources.parseNeuDye("Bucket of Dye", List.of("Earned by donating")).isEmpty());
	}

	@Test
	void setsAndTargets() {
		Catalog c = Catalog.build(Sources.parseHypixel(HYPIXEL), List.of(new Target("Aquamarine Dye", "7FFFD4", Source.DYE)), Known.load(), 1);
		ArmorSet strong = c.sets().stream().filter(s -> s.name().startsWith("Strong Dragon")).findFirst().orElseThrow();
		assertEquals("Strong Dragon (3p)", strong.name());
		assertEquals(List.of("CHESTPLATE", "LEGGINGS", "BOOTS"), List.copyOf(strong.slotHex().keySet()));
		assertEquals("D91E41", strong.slotHex().get("CHESTPLATE"));
		assertEquals("Combat", strong.category());
		assertTrue(c.sets().stream().anyMatch(s -> s.name().equals("Aquamarine Dye") && s.slotHex().size() == 4));
		// Rancher's Boots: its API colour is phase 1, CC5500 is phase 2.
		assertTrue(c.targets().contains(new Target("Rancher's Boots — phase 2", "CC5500", Source.PHASE, "RANCHERS_BOOTS")));
		// Pure colours are listed first, so 000000 is named Pure Black and not after an armor.
		assertEquals("Pure Black", Grade.of("000000", c.targets(), Grade.LIMITS, t -> false).target().name());
	}

	@Test
	void seymourAnalyzerFadesReplaceNeusEnds() {
		String json = """
			{"TARGET_COLORS": {"Pure Black": "000000", "Tentacle Dye": "324D6C", "Ghostly Boots - 0B0B0B": "0B0B0B"},
			 "FADE_DYES": {"Dusk Dye - Stage 1": "4F238A", "Dusk Dye - Stage 27": "FFA1A9", "Jerry - Stage 1": "6F5753"}}""";
		List<Target> neu = List.of(new Target("Aquamarine Dye", "7FFFD4", Source.DYE),
			new Target("Dusk Dye — stage 1", "4F238A", Source.FADE), new Target("Dusk Dye — stage 2", "542594", Source.FADE));
		List<Target> dyes = Sources.withSeymour(neu, json);
		assertTrue(dyes.contains(new Target("Dusk Dye - Stage 27", "FFA1A9", Source.FADE)));
		assertTrue(dyes.stream().noneMatch(t -> t.name().startsWith("Dusk Dye — stage"))); // NEU's two ends are gone
		assertThrows(Exception.class, () -> Sources.withSeymour(neu, "{\"items\": []}"));
		// In the catalog, its colours only come in where ours have nothing: Pure Black keeps our name, Tentacle Dye is new.
		Catalog c = Catalog.build(List.of(), dyes, Known.load(), 1);
		assertTrue(c.targets().stream().noneMatch(t -> t.hex().equals("000000") && t.source() == Source.SEYMOUR));
		assertTrue(c.targets().contains(new Target("Tentacle Dye", "324D6C", Source.SEYMOUR)));
		assertEquals("FFA1A9", Grade.of("FCA2AA", c.targets(), Grade.LIMITS, t -> false).target().hex()); // the reported helmet: T1 Dusk
	}

	@Test
	void kuudraTierLeavesTheName() {
		assertEquals("Fervor Chestplate", Catalog.shortName("Infernal Fervor Chestplate"));
		assertEquals("Crimson Boots", Catalog.shortName("Hot Crimson Boots"));
		assertEquals("Velvet Top Hat", Catalog.shortName("Velvet Top Hat"));
		assertEquals("Fiery Something", Catalog.shortName("Fiery Something")); // not a Kuudra set
	}

	@Test
	void setPiecesOfOneColourMerge() {
		Catalog c = Catalog.build(List.of(
			new Item("ANGLER_CHESTPLATE", "Angler Chestplate", "0B004F", "CHESTPLATE", "ANGLER", "Fishing", false),
			new Item("ANGLER_LEGGINGS", "Angler Leggings", "0B004F", "LEGGINGS", "ANGLER", "Fishing", false),
			new Item("ANGLER_BOOTS", "Angler Boots", "0B004F", "BOOTS", "ANGLER", "Fishing", false),
			new Item("SPEEDSTER_BOOTS", "Speedster Boots", "E0FCF7", "BOOTS", "SPEEDSTER", "Combat", false)), List.of(), Known.load(), 1);
		List<Grade> merged = c.mergeSets(Grade.ranked("0C0050", c.targets(), Grade.LIMITS,
			t -> t.source() != Source.ARMOR));
		assertEquals(List.of("Angler (3p)", "Speedster Boots"), merged.stream().map(g -> g.target().name()).toList());
		assertNull(merged.getFirst().target().itemId());
		// Angler has no helmet: a helmet in its colour is a fake; the boots are not.
		assertTrue(c.wrongSlot(merged.getFirst().target(), "HELMET"));
		assertFalse(c.wrongSlot(merged.getFirst().target(), "BOOTS"));
		assertFalse(c.wrongSlot(new Target("Pure Black", "000000", Source.PURE), "HELMET")); // not an armour colour
	}

	@Test
	void knownLoads() {
		Known k = Known.load();
		assertEquals(24, k.fairy.size());
		assertEquals(16, k.crystal.size());
		assertTrue(k.eligible.contains("POWER_WITHER_CHESTPLATE"));
		assertFalse(k.eligible.contains("MINING_CORE"));
		// Exotic: dragons yes; armour added after exotics could be made (Fig, Canopy, Helix, Backwater) never.
		assertTrue(k.kinds.get("EXOTIC").contains("STRONG_DRAGON_CHESTPLATE"));
		assertTrue(java.util.stream.Stream.of("FIG_", "CANOPY_", "HELIX_", "BACKWATER_").noneMatch(p -> k.kinds.get("EXOTIC").stream().anyMatch(i -> i.startsWith(p))));
		assertFalse(k.kinds.get("FAIRY").isEmpty());
		assertTrue(k.kinds.values().stream().noneMatch(ids -> ids.contains("MUSIC_PANTS"))); // Stereo Pants change colour by themselves
		assertTrue(k.animated("FAIRY_BOOTS"));
		assertEquals(List.of("CC5500", "000000"), k.normal("RANCHERS_BOOTS"));
	}
}
