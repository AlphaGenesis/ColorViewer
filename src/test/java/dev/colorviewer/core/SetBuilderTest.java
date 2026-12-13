package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.colorviewer.core.Catalog.ArmorSet;
import dev.colorviewer.core.SetBuilder.Pick;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SetBuilderTest {
	static Piece p(String uuid, String slot, String hex) {
		return new Piece(uuid, "X", uuid, hex, slot, Kind.SEYMOUR, "Chest", 0, null);
	}

	static ArmorSet yellow() {
		Map<String, String> s = new LinkedHashMap<>();
		Catalog.SLOTS.forEach(x -> s.put(x, "FFFF00"));
		return new ArmorSet("Pure Yellow", "Pure", s);
	}

	@Test
	void bestPicksTheClosestPerSlot() {
		List<Piece> pool = List.of(p("a", "HELMET", "FFFF10"), p("b", "HELMET", "FFFF01"), p("c", "BOOTS", "EEEE00"));
		Map<String, Pick> r = SetBuilder.best(yellow(), pool);
		assertEquals("b", r.get("HELMET").piece().uuid());
		assertNull(r.get("CHESTPLATE").piece()); // nothing for that slot
		assertEquals("c", r.get("BOOTS").piece().uuid());
	}

	@Test
	void theCleanestWithinReachWins() {
		Piece close = new Piece("close", "X", "close", "FFFF00", "HELMET", Kind.EXOTIC, "Chest", 0, Cleanliness.Badge.NONE);
		Piece clean = new Piece("clean", "X", "clean", "FFFA10", "HELMET", Kind.EXOTIC, "Chest", 0, Cleanliness.Badge.HYPERCLEAN);
		Piece far = new Piece("far", "X", "far", "0000FF", "HELMET", Kind.EXOTIC, "Chest", 0, Cleanliness.Badge.HYPERCLEAN);
		// Both within 5 ΔE: the hyperclean one, though not the closest; the far one never.
		assertEquals("clean", SetBuilder.best(yellow(), List.of(close, clean, far), 5, Piece::cleanRank).get("HELMET").piece().uuid());
		// Nothing within reach: the closest.
		assertEquals("near", SetBuilder.best(yellow(), List.of(far, p("near", "HELMET", "FFFF10")), 0.001, Piece::cleanRank).get("HELMET").piece().uuid());
	}

	@Test
	void coherentGroupsPiecesByLook() {
		Piece blackHelm = new Piece("bh", "X", "bh", "000000", "HELMET", Kind.EXOTIC, "Chest", 0, Cleanliness.Badge.NONE);
		Piece blueHelm = new Piece("uh", "X", "uh", "0000FF", "HELMET", Kind.EXOTIC, "Chest", 0, null);
		Piece blackChest = new Piece("bc", "X", "bc", "030303", "CHESTPLATE", Kind.EXOTIC, "Chest", 0, Cleanliness.Badge.NONE);
		Piece cleanBlackChest = new Piece("cc", "X", "cc", "050505", "CHESTPLATE", Kind.EXOTIC, "Chest", 0, Cleanliness.Badge.HYPERCLEAN);
		Piece blueChest = new Piece("uc", "X", "uc", "0000F0", "CHESTPLATE", Kind.EXOTIC, "Chest", 0, null);
		List<SetBuilder.Combo> c = SetBuilder.coherent(List.of("HELMET", "CHESTPLATE"), List.of(blueHelm, blackHelm, blackChest, cleanBlackChest, blueChest), Piece::cleanRank);
		// The two blacks go together (the hyperclean chestplate, about as close), as do the two blues; the black pair is the more even.
		assertEquals("bh", c.getFirst().pieces().get("HELMET").uuid());
		assertEquals("cc", c.getFirst().pieces().get("CHESTPLATE").uuid());
		assertTrue(c.stream().anyMatch(x -> x.pieces().get("HELMET").uuid().equals("uh") && x.pieces().get("CHESTPLATE").uuid().equals("uc")));
		assertTrue(c.getFirst().spread() < 2);
	}

	@Test
	void packBuildsAsManySetsAsItCanThenTheCheapest() {
		Piece h1 = p("h1", "HELMET", "000000"), h2 = p("h2", "HELMET", "000000"), b1 = p("b1", "BOOTS", "000000");
		// A would rather have h1, but only h1 fits B: A moves to h2 so both are built; C wants a boots piece already taken.
		Map<String, Map<Piece, Double>> a = new LinkedHashMap<>(), b = new LinkedHashMap<>(), c = new LinkedHashMap<>(), d = new LinkedHashMap<>();
		a.put("HELMET", new LinkedHashMap<>(Map.of(h1, 0.1)));
		a.get("HELMET").put(h2, 2.0);
		b.put("HELMET", Map.of(h1, 0.5));
		b.put("BOOTS", Map.of(b1, 0.2));
		c.put("BOOTS", Map.of(b1, 3.0));
		d.put("HELMET", Map.of()); // nothing fits it
		List<Map<String, Piece>> r = SetBuilder.pack(List.of(a, b, c, d));
		assertEquals(h2, r.get(0).get("HELMET"));
		assertEquals(h1, r.get(1).get("HELMET"));
		assertEquals(b1, r.get(1).get("BOOTS"));
		assertNull(r.get(2));
		assertNull(r.get(3));
	}

	@Test
	void packSkipsACheapSetThatWouldBlockTwo() {
		Piece h = p("h", "HELMET", "000000"), b = p("b", "BOOTS", "000000");
		// A, the cheapest, needs both pieces: built first, it would leave nothing for B and C, two sets instead of one.
		Map<String, Map<Piece, Double>> a = new LinkedHashMap<>(), x = new LinkedHashMap<>(), c = new LinkedHashMap<>();
		a.put("HELMET", Map.of(h, 0.1));
		a.put("BOOTS", Map.of(b, 0.1));
		x.put("HELMET", Map.of(h, 3.0));
		c.put("BOOTS", Map.of(b, 3.0));
		List<Map<String, Piece>> r = SetBuilder.pack(List.of(a, x, c));
		assertNull(r.get(0));
		assertEquals(h, r.get(1).get("HELMET"));
		assertEquals(b, r.get(2).get("BOOTS"));
	}

	@Test
	void assignFindsTheLowestTotal() {
		// Row 0 alone would take column 0 (1 < 2), but rows 0 → 1 and 1 → 0 cost 3 in all, against 1 + 5.
		assertArrayEquals(new int[] {1, 0}, SetBuilder.assign(new double[][] {{1, 2}, {1, 5}}));
	}

	@Test
	void emptyPool() {
		assertTrue(SetBuilder.best(yellow(), List.of()).values().stream().allMatch(x -> x.piece() == null));
	}
}
