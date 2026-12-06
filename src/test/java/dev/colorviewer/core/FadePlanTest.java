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

	@Test
	void smartFindsFadesOfFourOwnedPieces() {
		List<Piece> pool = new java.util.ArrayList<>(GREYS);
		pool.add(p("twin", "BOOTS", "7D7D7D")); // the same hex twice: one fade, not two
		List<FadePlan.Fade> found = FadePlan.smart(pool, 1, 2, 4);
		assertEquals(1, found.size());
		assertEquals(List.of("h", "c", "l", "b"), found.getFirst().pieces().stream().map(Piece::uuid).toList());
		assertTrue(found.getFirst().lo() >= 2 && found.getFirst().hi() <= 4);
		assertTrue(FadePlan.smart(pool, -1, 2, 4).isEmpty()); // they get lighter, not darker
		assertTrue(FadePlan.smart(pool, 1, 3, 4).isEmpty()); // steps under 3
	}

	@Test
	void checkFindsFadesThroughTwoPiecesWithTheRestToFind() {
		// Only the grey helmet and boots: the chestplate and leggings are worked out between them, to find.
		List<Piece> ends = List.of(GREYS.get(0), GREYS.get(3));
		List<FadePlan.Found> found = FadePlan.check(ends, 1, 0, 10, 2, h -> h);
		assertEquals(1, found.size());
		FadePlan.Found f = found.getFirst();
		assertEquals(2, f.owned());
		assertEquals("h", f.slots().getFirst().piece().uuid());
		assertNull(f.slots().get(1).piece());
		assertEquals(ColorMath.deltaE("6A6A6A", "7D7D7D") / 3, f.hi(), 0.5);
		// The whole ramp owned: the fade of all four comes first; too small a range or the other direction finds none.
		assertEquals(4, FadePlan.check(GREYS, 1, 0, 10, 2, h -> h).getFirst().owned());
		assertTrue(FadePlan.check(ends, 1, 5, 10, 2, h -> h).isEmpty());
		assertTrue(FadePlan.check(ends, -1, 0, 10, 2, h -> h).isEmpty());
	}

	@Test
	void families() {
		assertEquals(0, FadePlan.family("FF0000"));
		assertEquals(4, FadePlan.family("1E90FF"));
		assertEquals(FadePlan.GREYS, FadePlan.family("808080"));
	}
}
