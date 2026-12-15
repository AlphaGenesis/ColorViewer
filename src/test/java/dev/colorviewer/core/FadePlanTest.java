package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class FadePlanTest {
	static Piece p(String uuid, String slot, String hex) {
		return new Piece(uuid, "X", uuid, hex, slot, Kind.SEYMOUR, "Chest", 0, null);
	}

	/** A grey ramp, about 2.4 ΔE between neighbours, lighter down the slots. */
	static final List<Piece> GREYS = List.of(p("h", "HELMET", "6A6A6A"), p("c", "CHESTPLATE", "707070"), p("l", "LEGGINGS", "777777"),
		p("b", "BOOTS", "7D7D7D"));

	@Test
	void aPatternPicksYourClosestPiece() {
		var owned = new FadePlan.Owned(List.of(p("off", "BOOTS", "11050A"), p("edge", "BOOTS", "0F000F"), p("mid", "BOOTS", "090708"), p("hat", "HELMET", "080808"), p("red", "BOOTS", "B03030")));
		// Of those in the pattern, the one nearest its middle (080808); of that slot only.
		assertEquals("mid", owned.matching("0x0x0x", "BOOTS", 5).uuid());
		assertEquals("edge", owned.matching("0F0x0F", "BOOTS", 5).uuid());
		// None in it: the closest to any of its colours (B13030 here), within the max ΔE; else none.
		assertEquals("red", owned.matching("B1303x", "BOOTS", 5).uuid());
		assertNull(owned.matching("B1303x", "BOOTS", 0.1));
		assertNull(owned.matching("0x0xFx", "BOOTS", 5));
		assertEquals("F80808", FadePlan.middle("fx0X08"));
	}

	@Test
	void labRoundTrips() {
		for (String hex : List.of("8B1A1A", "00FF00", "1E5A1E", "FFFFFF", "000000", "7FFFD4")) assertEquals(hex, ColorMath.hex(ColorMath.rgbOf(ColorMath.lab(hex))));
	}

	@Test
	void gradientGoesStraightInEqualSteps() {
		// Green to dark green, nothing owned: the middle colours split the way in three, every piece missing.
		List<FadePlan.Slot> f = FadePlan.gradient("00FF00", "1E5A1E", 5, List.of());
		assertEquals(List.of("00FF00", "1E5A1E"), List.of(f.getFirst().want(), f.getLast().want()));
		double step = ColorMath.deltaE("00FF00", "1E5A1E") / 3;
		for (int j = 1; j < 4; j++) {
			assertNull(f.get(j).piece());
			assertEquals(step, ColorMath.deltaE(f.get(j - 1).want(), f.get(j).want()), 0.5); // hex rounding
		}
		// The grey ramp: its own ends give back its four pieces; one too far from the way is left out.
		assertEquals(List.of("h", "c", "l", "b"), FadePlan.gradient("6A6A6A", "7D7D7D", 5, GREYS).stream().map(s -> s.piece().uuid()).toList());
		List<Piece> off = List.of(GREYS.get(0), p("red", "CHESTPLATE", "B03030"), GREYS.get(2), GREYS.get(3));
		assertNull(FadePlan.gradient("6A6A6A", "7D7D7D", 5, off).get(1).piece());
	}

	@Test
	void gradientOverTheSlotsChosenSnapsToAPalette() {
		// No helmet: chestplate to boots, the leggings halfway; on a palette, the leggings want its closest colour.
		List<String> slots = List.of("CHESTPLATE", "LEGGINGS", "BOOTS");
		List<FadePlan.Slot> f = FadePlan.gradient("6A6A6A", "7D7D7D", slots, 5, GREYS, h -> h);
		assertEquals(3, f.size());
		assertEquals(List.of("c", "l", "b"), f.stream().map(s -> s.piece().uuid()).toList()); // each slot's own piece
		List<FadePlan.Slot> snapped = FadePlan.gradient("6A6A6A", "7D7D7D", slots, 5, List.of(), h -> "777777");
		assertEquals(List.of("6A6A6A", "777777", "7D7D7D"), snapped.stream().map(FadePlan.Slot::want).toList());
	}

	static FadePlan.Owned owned(List<Piece> pool) {
		return new FadePlan.Owned(pool);
	}

	@Test
	void smartFindsFadesOfFourOwnedPieces() {
		List<Piece> pool = new java.util.ArrayList<>(GREYS);
		pool.add(p("twin", "BOOTS", "7D7D7D")); // the same hex twice: one fade, not two
		List<FadePlan.Found> found = FadePlan.smart(owned(pool), Catalog.SLOTS, 5, h -> h, 0);
		assertEquals(1, found.size());
		assertEquals(List.of("h", "c", "l", "b"), found.getFirst().slots().stream().map(s -> s.piece().uuid()).toList());
		assertEquals(1, FadePlan.smart(owned(pool), Catalog.SLOTS, 5, h -> h, 1).size()); // they get lighter
		assertTrue(FadePlan.smart(owned(pool), Catalog.SLOTS, 5, h -> h, -1).isEmpty()); // not darker
		List<Piece> off = List.of(GREYS.get(0), p("red", "CHESTPLATE", "B03030"), GREYS.get(2), GREYS.get(3));
		assertTrue(FadePlan.smart(owned(off), Catalog.SLOTS, 5, h -> h, 0).isEmpty()); // a chestplate far from the line
	}

	@Test
	void smartFindsBigStepsAndSkipsFlatSets() {
		// Dark red to light red, about 15 ΔE a step: the old search (2 to 4 a step) never saw it.
		List<FadePlan.Slot> line = FadePlan.gradient("5A0A0A", "F08080", 5, List.of());
		List<Piece> reds = new java.util.ArrayList<>();
		for (int j = 0; j < 4; j++) reds.add(p("r" + j, Catalog.SLOTS.get(j), line.get(j).want()));
		assertTrue(ColorMath.deltaE("5A0A0A", "F08080") / 3 > 10);
		List<FadePlan.Found> found = FadePlan.smart(owned(reds), Catalog.SLOTS, 1, h -> h, 0);
		assertEquals(1, found.size());
		assertEquals(0, found.getFirst().off(), 0.5);
		// The same hex four times is not a fade.
		List<Piece> flat = Catalog.SLOTS.stream().map(s -> p(s, s, "B03030")).toList();
		assertTrue(FadePlan.smart(owned(flat), Catalog.SLOTS, 5, h -> h, 0).isEmpty());
	}

	/** The search sorted by lightness finds what looking at every piece finds, by both formulas. */
	@Test
	void closestMissesNone() {
		java.util.Random r = new java.util.Random(1);
		List<Piece> pool = new java.util.ArrayList<>();
		for (int i = 0; i < 300; i++) pool.add(p("r" + i, "BOOTS", String.format("%06X", r.nextInt(1 << 24))));
		FadePlan.Owned o = owned(pool);
		try {
			for (boolean on : new boolean[] {false, true}) {
				ColorMath.ciede2000 = on;
				for (int i = 0; i < 2000; i++) {
					String want = String.format("%06X", r.nextInt(1 << 24));
					double max = r.nextInt(31);
					assertEquals(FadePlan.owned(want, "BOOTS", max, pool), o.closest(ColorMath.lab(want), "BOOTS", max), want + " " + max + " " + on);
				}
			}
		} finally {
			ColorMath.ciede2000 = false;
		}
	}

	/** What skips the far pieces is never over their CIEDE2000: random colours, and each with one near it (blues too, where the formula turns). */
	@Test
	void leastIsUnderCiede2000() {
		java.util.Random r = new java.util.Random(2);
		for (int i = 0; i < 400_000; i++) {
			double[] p = {r.nextDouble() * 100, r.nextDouble() * 220 - 110, r.nextDouble() * 220 - 110};
			double by = r.nextBoolean() ? 200 : 20;
			double[] q = {p[0] + (r.nextDouble() - 0.5) * by / 5, p[1] + (r.nextDouble() - 0.5) * by, p[2] + (r.nextDouble() - 0.5) * by};
			double least = FadePlan.Owned.least2000(p, q), de = ColorMath.de2000(p, q);
			assertTrue(least <= de + 1e-9, () -> least + " > " + de + " for " + java.util.Arrays.toString(p) + " " + java.util.Arrays.toString(q));
		}
	}

	@Test
	void customCombosAreWhatSmartFinds() {
		FadePlan.Owned o = owned(GREYS);
		String[] c = new String[4];
		assertEquals(-1, FadePlan.combos(c, Catalog.SLOTS, 5, o, h -> h)); // no end yet: unknown
		c[0] = "6A6A6A";
		assertEquals(1, FadePlan.combos(c, Catalog.SLOTS, 5, o, h -> h)); // the boots tried among yours: one finishes it
		c[3] = "7D7D7D";
		assertEquals(1, FadePlan.combos(c, Catalog.SLOTS, 5, o, h -> h));
		c[3] = "B03030";
		assertEquals(0, FadePlan.combos(c, Catalog.SLOTS, 5, o, h -> h)); // not owned, and the middle is off the line
		assertEquals(0, FadePlan.combos(new String[] {"6A6A6A", null, null, null}, Catalog.SLOTS, 5, owned(GREYS.subList(0, 3)), h -> h)); // no boots at all
		// Every helmet: as many combos on Custom as fades starting from it on Smart fade.
		List<Piece> pool = new java.util.ArrayList<>(GREYS);
		pool.add(p("h2", "HELMET", "646464"));
		pool.add(p("b2", "BOOTS", "838383"));
		FadePlan.Owned big = owned(pool);
		List<FadePlan.Found> smart = FadePlan.smart(big, Catalog.SLOTS, 5, h -> h, 0);
		for (Piece h : big.of("HELMET")) {
			String[] with = {h.hex(), null, null, null};
			assertEquals(smart.stream().filter(f -> f.slots().getFirst().piece().hex().equals(h.hex())).count(),
				(long) FadePlan.combos(with, Catalog.SLOTS, 5, big, x -> x));
		}
	}

	@Test
	void aSetWithoutAHelmet() {
		List<String> slots = List.of("CHESTPLATE", "LEGGINGS", "BOOTS");
		List<FadePlan.Found> found = FadePlan.smart(owned(GREYS), slots, 5, h -> h, 0);
		assertEquals(1, found.size());
		assertNull(found.getFirst().slots().getFirst()); // no helmet in the set
		assertEquals(List.of("c", "l", "b"), found.getFirst().slots().subList(1, 4).stream().map(s -> s.piece().uuid()).toList());
	}

	@Test
	void families() {
		assertEquals(0, FadePlan.family("FF0000"));
		assertEquals(4, FadePlan.family("1E90FF"));
		assertEquals(FadePlan.GREYS, FadePlan.family("808080"));
	}

	@Test
	void shadeKeepsTheColourAtHalfAndGoesToWhiteOrBlackAtTheEnds() {
		assertEquals(0x2F6FD6, FadePlan.shade(0x2F6FD6, 0.5));
		assertEquals(0xFFFFFF, FadePlan.shade(0x2F6FD6, 1));
		assertEquals(0x000000, FadePlan.shade(0x2F6FD6, 0));
		assertEquals(0x80B0FF, FadePlan.shade(0x0060FF, 0.75)); // half-way to white
		assertEquals(0x003080, FadePlan.shade(0x0060FF, 0.25)); // half-way to black
	}
}
