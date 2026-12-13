package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HexPatternTest {
	@Test
	void patterns() {
		assertEquals("paired", HexPattern.of("AABBCC"));
		assertEquals("repeating", HexPattern.of("12A12A"));
		assertEquals("palindrome", HexPattern.of("12AA21"));
		assertEquals("AxBxCx", HexPattern.of("A1A2A3"));
		assertEquals("quad", HexPattern.of("555586"));
		assertEquals("quint", HexPattern.of("1EEEEE"));
		assertEquals("FACADE", HexPattern.of("FACADE"));
		assertEquals("BEEF", HexPattern.of("12BEEF"));
		assertNull(HexPattern.of("123456"));
	}

	@Test
	void allPatternsNotJustTheFirst() {
		assertEquals(java.util.Set.of("paired", "repeating", "palindrome", "axbxcx", "sextuple"), HexPattern.all("555555"));
		assertEquals(java.util.Set.of("quad"), HexPattern.all("555586"));
		assertEquals(java.util.Set.of("word"), HexPattern.all("12BEEF"));
		assertEquals(java.util.Set.of("word"), HexPattern.all("D3CAD3")); // a fake word counts
		assertEquals(java.util.Set.of(), HexPattern.all("123456"));
	}

	@Test
	void sixLetterWordsAndFakeWords() {
		assertEquals(new HexPattern.Word("FACADE", false), HexPattern.word("FACADE"));
		assertEquals(new HexPattern.Word("DECADE", true), HexPattern.word("D3CAD3"));
		assertEquals(new HexPattern.Word("BADASS", true), HexPattern.word("BADA55"));
		assertEquals("Fake BADASS", HexPattern.of("BADA55"));
		assertEquals(new HexPattern.Word("BEEF", false), HexPattern.word("12BEEF")); // a word inside
		assertNull(HexPattern.word("12B33F")); // never fake inside, but yours
	}

	@Test
	void yourWordsAndFakesOff() {
		try {
			HexPattern.custom = java.util.Set.of("BEEF", "COFFEE", "LOL", "DAD");
			assertEquals("Fake BEEF", HexPattern.of("12B33F")); // 3 for E
			assertEquals("BEEF", HexPattern.of("12BEEF")); // as it is: not fake
			assertEquals("Fake COFFEE", HexPattern.of("C0FFEE"));
			assertEquals("Fake LOL", HexPattern.of("A101F2"));
			assertEquals("DAD", HexPattern.of("DADDAD")); // yours before its pattern (repeating)
			assertTrue(HexPattern.spells("COFFEE") && !HexPattern.spells("HELLO") && !HexPattern.spells("BE") && !HexPattern.spells("C0FFEE"));
			HexPattern.fakes = false;
			assertEquals("FEE", HexPattern.of("C0FFEE")); // a known word in it
			assertEquals("CAD", HexPattern.of("D3CAD3")); // not DECADE
			assertEquals("BEEF", HexPattern.of("12BEEF"));
		} finally {
			HexPattern.custom = java.util.Set.of();
			HexPattern.fakes = true;
		}
	}
}
