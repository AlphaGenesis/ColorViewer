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
		// /cv locate: one hex or pattern alone, any case; anything else, nothing.
		assertEquals(List.of(new ListMatch.Want("7D7D7D", null)), ListMatch.parse("7d7d7d"));
		assertEquals(List.of(new ListMatch.Want("0x0x0x", null)), ListMatch.parse("0X0X0X"));
		assertEquals(List.of(), ListMatch.parse("7d7d7"));
	}

	static List<String> pieces(String text) {
		return ListMatch.pieces(text).stream().map(p -> p.slot() + " " + p.hex() + " " + p.kind()).toList();
	}

	/** The mod's own text export: the piece is the one its line names first, its kind is under it; no hex of its closest colour's name or of its tags, nor what they miss. */
	@Test
	void piecesOfATextExport() {
		String export = """
			1. Boots | #D3CAD3 | DxCxDx
			Closest : Strong Dragon Helmet | ΔE 0.80 | ABS 2 | Fade Fake DECADE

			2. Helmet | #3A86FF | 3x8xFx
			Kind : Exotic | HYPERCLEAN

			3. Chestplate | #6A6A6A | 6x6x6x
			Closest : Ghostly Boots - 686868 | ΔE 0.81 | ABS 6 | AxBxCx

			MISSING FOR YOUR SETS

			1. Leggings | #123456 | 1x3x5x
			For : Pure Blue
			""";
		assertEquals(List.of("BOOTS D3CAD3 SEYMOUR", "HELMET 3A86FF EXOTIC", "CHESTPLATE 6A6A6A SEYMOUR"), pieces(export));
		// Compare reads the same pieces, and the one they look for.
		assertEquals(List.of(new ListMatch.Want("D3CAD3", "BOOTS"), new ListMatch.Want("3A86FF", "HELMET"), new ListMatch.Want("6A6A6A", "CHESTPLATE"),
			new ListMatch.Want("123456", "LEGGINGS")), ListMatch.parse(export));
	}

	/** Its Google Sheets copy: a tab between two cells, the kind in capitals in the tags. */
	@Test
	void piecesOfASheetCopy() {
		assertEquals(List.of("HELMET CFFCFF SEYMOUR", "BOOTS D3CAD3 SEYMOUR", "CHESTPLATE FCF3FF CRYSTAL"), pieces(String.join("\n",
			"Name\tBid\tPiece\tHex\tClosest\tΔE\tABS\tTags",
			"\t\tHelmet\t#CFFCFF - CxFxFx\tT0 Beach - Stage 51\t0,80\t2\tFade",
			"\t\tBoots\t#D3CAD3 - DxCxDx\tT1 Strong Dragon Helmet\t1,20\t5\tFake DECADE",
			"\t\tChestplate\t#FCF3FF - FxFxFx\t\t\t\tCRYSTAL - CLEAN")));
	}

	/** Any list with a piece and its hex on a line: no kind said; a hex alone or a pattern is no piece. */
	@Test
	void piecesOfAnyList() {
		assertEquals(List.of("CHESTPLATE 149DFC null", "BOOTS A5C4E6 null", "HELMET 112233 null", "HELMET 445566 null", "HELMET 778899 null"), pieces("""
			Cashmere Jacket | #149DFC | Top: Old Dragon Helmet - Stage 12 | ΔE: 0.56 | Abs: 7
			#00FF00
			boots a5c4e6
			LF leggings 4x8x6x
			Helmets: #112233, #445566
			helm #778899
			"""));
		assertEquals(List.of(), pieces(""));
		assertEquals(List.of(), pieces("MISSING FOR YOUR SETS"));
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

	@Test
	void ownedPieceMeetsAMissingRow() {
		List<Piece> mine = List.of(p("far", "BOOTS", "0000FF"), p("t1", "BOOTS", "FF1400"), p("t0", "BOOTS", "FF0A00"), p("same", "BOOTS", "FF0000"));
		// T1 wanted: T0 and PERFECT are as good, the closest is taken.
		assertEquals("same", ListMatch.owned(mine, "FF0000", java.util.EnumSet.of(Grade.Tier.T1), 0).uuid());
		assertEquals("t0", ListMatch.owned(mine.subList(0, 3), "FF0000", java.util.EnumSet.of(Grade.Tier.T0), 0).uuid());
		assertNull(ListMatch.owned(mine.subList(0, 2), "FF0000", java.util.EnumSet.of(Grade.Tier.T0), 0));
		// No tier wanted: within the max ΔE.
		assertEquals("t1", ListMatch.owned(mine.subList(0, 2), "FF0000", null, 5).uuid());
		assertNull(ListMatch.owned(mine.subList(0, 2), "FF0000", java.util.Set.of(), 0.5));
	}
}
