package dev.colorviewer.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HexPatternTest {
	/** A word searched: in the hex as it is, or with 3, 4 and 5 for E, A and S while fake words count. */
	@Test
	void holdsAWord() {
		assertTrue(HexPattern.holds("12BEEF", "BEEF"));
		assertTrue(HexPattern.holds("12B33F", "BEEF"));
		assertTrue(HexPattern.holds("D3CAD3", "DECADE"));
		assertTrue(HexPattern.holds("0BA550", "BASS"));
		assertFalse(HexPattern.holds("123456", "BEEF"));
		assertFalse(HexPattern.holds("12BEEF", "BE")); // too short to be a word
		HexPattern.fakes = false;
		try {
			assertFalse(HexPattern.holds("12B33F", "BEEF"));
			assertTrue(HexPattern.holds("12BEEF", "BEEF"));
		} finally {
			HexPattern.fakes = true;
		}
	}

	@Test
	void patterns() {
		assertEquals("Paired", HexPattern.pattern("AABBCC"));
		assertEquals("Repeating", HexPattern.pattern("12A12A"));
		assertEquals("Palindrome", HexPattern.pattern("12AA21"));
		assertEquals("AxBxCx", HexPattern.pattern("A1A2A3"));
		assertEquals("Quad", HexPattern.pattern("555586"));
		assertEquals("Quint", HexPattern.pattern("1EEEEE"));
		assertNull(HexPattern.pattern("FACADE")); // a word is not a pattern
		assertNull(HexPattern.pattern("123456"));
	}

	@Test
	void aPatternAndAWordTogether() {
		assertEquals("Paired", HexPattern.pattern("BBEEFF"));
		assertEquals("BEEF", HexPattern.word("BBEEFF").toString());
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
		assertEquals("Fake BADASS", HexPattern.word("BADA55").toString());
		assertEquals(new HexPattern.Word("BEEF", false), HexPattern.word("12BEEF")); // a word inside
		assertNull(HexPattern.word("12B33F")); // never fake inside, but yours
	}

	@Test
	void slang() {
		assertEquals("BBC", HexPattern.word("12BBC4").toString());
		assertEquals("Fake BASED", HexPattern.word("1BA5ED").toString());
		assertEquals("Fake SASS", HexPattern.word("15A552").toString()); // inside too
		assertNull(HexPattern.word("12B4E6")); // three letters (BAE) with digits: too common to count
		assertTrue(HexPattern.known().containsAll(java.util.List.of("BEEF", "BADASS", "BASED", "BBC")));
		assertNull(HexPattern.word("60A7ED")); // GOATED: only 3, 4 and 5 stand for letters
		for (String w : HexPattern.known()) assertTrue(HexPattern.spells(w), w);
		try {
			HexPattern.fakes = false;
			assertNull(HexPattern.word("1BA5E2"));
		} finally {
			HexPattern.fakes = true;
		}
	}

	@Test
	void yourWordsAndFakesOff() {
		try {
			HexPattern.custom = java.util.Set.of("BEEF", "C0FFEE", "DAD");
			assertEquals("Fake BEEF", HexPattern.word("12B33F").toString()); // 3 for E
			assertEquals("BEEF", HexPattern.word("12BEEF").toString()); // as it is: not fake
			assertEquals("C0FFEE", HexPattern.word("C0FFEE").toString()); // typed as it is
			assertEquals("DAD", HexPattern.word("DADDAD").toString());
			assertEquals("Repeating", HexPattern.pattern("DADDAD")); // yours does not hide its pattern
			assertTrue(HexPattern.spells("C0FFEE") && HexPattern.spells("BADASS") && !HexPattern.spells("BE"));
			for (String w : "COFFEE GOAT LOL TEE ZED".split(" ")) assertFalse(HexPattern.spells(w), w); // no such letter in a hex
			HexPattern.fakes = false;
			assertEquals("FEE", HexPattern.word("C1FFEE").toString()); // a known word in it
			assertEquals("CAD", HexPattern.word("D3CAD3").toString()); // not DECADE
			assertEquals("BEEF", HexPattern.word("12BEEF").toString());
		} finally {
			HexPattern.custom = java.util.Set.of();
			HexPattern.fakes = true;
		}
	}

	@Test
	void aWordSwitchedOffIsNotFound() {
		HexPattern.off = java.util.Set.of("BEEF", "DECADE", "C0C0A");
		HexPattern.custom = java.util.Set.of("C0C0A");
		try {
			assertEquals("BEE", HexPattern.word("12BEEF").toString()); // BEEF off: the shorter word left
			assertEquals("CAD", HexPattern.word("D3CAD3").toString()); // DECADE off: CAD left
			assertNull(HexPattern.word("C0C0A1")); // yours, off
			assertEquals("FACADE", HexPattern.word("FACADE").toString()); // the others still count
		} finally {
			HexPattern.off = java.util.Set.of();
			HexPattern.custom = java.util.Set.of();
		}
	}
}
