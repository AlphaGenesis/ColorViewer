package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ListMatchTest {
	static Piece p(String uuid, String slot, String hex) {
		return new Piece(uuid, "X", uuid, hex, slot, Kind.SEYMOUR, "Chest (1, 2, 3)", 0, null);
	}

	@Test
	void axbxcxAndPatterns() {
		assertEquals("0xFx0x", HexPattern.axbxcx("00FF00"));
		assertEquals("AxCxEx", HexPattern.axbxcx("A5C4E6"));
		assertTrue(HexPattern.fits("4x8x6x", "4F8F6F"));
		assertFalse(HexPattern.fits("4x8x6x", "4F8F7F"));
	}

	@Test
	void parsesHexesPatternsAndSlots() {
		List<ListMatch.Want> w = ListMatch.parse("""
			Helmet | #00FF00 | 0xFx0x
			LF boots 4x8x6x
			chestplate: a5c4e6, also DEFACE
			nothing here 123
			helmet 112233 or 4x5x6x
			""");
		assertEquals(new ListMatch.Want("00FF00", "HELMET"), w.get(0)); // its own AxBxCx beside it is not a want
		assertEquals(new ListMatch.Want("4x8x6x", "BOOTS"), w.get(1));
		assertEquals(new ListMatch.Want("A5C4E6", "CHESTPLATE"), w.get(2));
		assertEquals(new ListMatch.Want("DEFACE", "CHESTPLATE"), w.get(3));
		assertEquals(new ListMatch.Want("112233", "HELMET"), w.get(4));
		assertEquals(new ListMatch.Want("4x5x6x", "HELMET"), w.get(5)); // another family: still one
		assertEquals(6, w.size());
	}

	@Test
	void hitsByDeltaOrFamily() {
		List<Piece> mine = List.of(p("near", "BOOTS", "4F8F6E"), p("family", "BOOTS", "408060"), p("helmet", "HELMET", "4F8F6F"));
		ListMatch.Want want = new ListMatch.Want("4F8F6F", "BOOTS");
		assertEquals(List.of("near"), ListMatch.hits(want, mine, 2, false).stream().map(h -> h.piece().uuid()).toList());
		assertEquals(List.of("near", "family"), ListMatch.hits(want, mine, 2, true).stream().map(h -> h.piece().uuid()).toList());
		assertEquals(3, ListMatch.hits(new ListMatch.Want("4x8x6x", null), mine, 0, false).size()); // a pattern: its family, any slot
	}

	@Test
	void listingNumbersEachPiece() {
		String text = SetExport.listing(List.of(new SetExport.Listed("Helmet", "00FF00", "Closest : Pure Green | ΔE 1.5 | ABS 20"),
			new SetExport.Listed("Boots", "A5C4E6", null)));
		assertEquals("1. Helmet | #00FF00 | 0xFx0x\nClosest : Pure Green | ΔE 1.5 | ABS 20\n\n2. Boots | #A5C4E6 | AxCxEx\n", text);
	}
}
